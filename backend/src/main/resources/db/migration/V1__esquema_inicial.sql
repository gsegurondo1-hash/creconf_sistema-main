-- =====================================================================
-- CRECONF - Sistema Integral de Gestión de Pedidos, Producción,
-- Inventario y Atención al Cliente
-- V1__esquema_inicial.sql
-- Basado en el diseño de datos del perfil de proyecto (Cap. 4.2.2),
-- revisado y reforzado para producción: tipos ENUM completos, columna
-- de contraseña, índices por volumen real (~4.000 pedidos/mes),
-- constraints de integridad y corrección de la función de bitácora.
-- =====================================================================

CREATE EXTENSION IF NOT EXISTS pgcrypto;

-- =====================================================================
-- 1) TIPOS ENUM
-- =====================================================================

CREATE TYPE tipo_dificultad AS ENUM ('Baja', 'Media', 'Alta');

CREATE TYPE estado_pago_enum AS ENUM (
    'Pendiente',
    'Anticipo 50%',
    'Pagado Total'
);

CREATE TYPE estado_pedido_enum AS ENUM (
    'Registrado',
    'Coordinando Diseño',
    'Diseño Aprobado',
    'Coordinando Lista',
    'En Producción',
    'Listo para Despacho',
    'Entregado',
    'Cancelado'
);

CREATE TYPE estado_diseno_enum AS ENUM (
    'Pendiente',
    'En Proceso',
    'Aprobado',
    'Rechazado'
);

CREATE TYPE estado_confirmacion_pago AS ENUM (
    'Pendiente',
    'Verificado',
    'Rechazado'
);

CREATE TYPE tipo_almacen_enum AS ENUM (
    'Sobrante de Producción',
    'Muestra de Exhibición',
    'Remate'
);

CREATE TYPE tipo_entrega_enum AS ENUM (
    'Retiro en Almacén',
    'Delivery Local',
    'Envío Nacional'
);

CREATE TYPE estado_despacho_enum AS ENUM (
    'Programado',
    'En Tránsito',
    'Entregado',
    'Observado'
);

CREATE TYPE etapa_produccion_enum AS ENUM (
    'Corte',
    'Impresión',
    'Confección',
    'Plancha',
    'Terminado'
);

CREATE TYPE estado_etapa_enum AS ENUM (
    'En Proceso',
    'Completado'
);

CREATE TYPE estado_reposicion_enum AS ENUM (
    'Pendiente',
    'En Proceso',
    'Rehecho',
    'Aprobado',
    'Rechazado'
);

CREATE TYPE estado_factura_enum AS ENUM (
    'Emitida',
    'Anulada'
);

CREATE TYPE tipo_movimiento_enum AS ENUM (
    'Entrada',
    'Salida'
);

-- =====================================================================
-- 2) TABLAS BASE (Usuarios y Roles)
-- =====================================================================

CREATE TABLE rol (
    id_rol      SERIAL PRIMARY KEY,
    nombre      VARCHAR(50) NOT NULL UNIQUE,
    descripcion TEXT,
    habilitado  BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE usuario (
    id_usuario     SERIAL PRIMARY KEY,
    id_rol         INT NOT NULL,
    nombre         VARCHAR(150) NOT NULL,
    telefono       VARCHAR(30),
    email          VARCHAR(100) NOT NULL UNIQUE,
    password       VARCHAR(255) NOT NULL,
    direccion      TEXT,
    fecha_registro TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    habilitado     BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT fk_usuario_rol FOREIGN KEY (id_rol) REFERENCES rol (id_rol)
);

CREATE TABLE cliente (
    id_cliente    SERIAL PRIMARY KEY,
    id_usuario    INT NOT NULL UNIQUE,
    nombre        VARCHAR(150) NOT NULL,
    telefono      VARCHAR(30),
    nro_documento VARCHAR(30) NOT NULL UNIQUE,
    ciudad        VARCHAR(50) NOT NULL,
    habilitado    BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT fk_cliente_usuario FOREIGN KEY (id_usuario)
        REFERENCES usuario (id_usuario) ON DELETE CASCADE
);

CREATE TABLE empleado (
    id_empleado      SERIAL PRIMARY KEY,
    id_usuario       INT NOT NULL UNIQUE,
    tipo_contrato    VARCHAR(50) NOT NULL,
    area_responsable VARCHAR(50) NOT NULL,
    habilitado       BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT fk_empleado_usuario FOREIGN KEY (id_usuario)
        REFERENCES usuario (id_usuario) ON DELETE CASCADE
);

-- =====================================================================
-- 3) CATÁLOGO DE PRODUCTOS
-- =====================================================================

CREATE TABLE tipo_producto (
    id_tipo_producto        SERIAL PRIMARY KEY,
    nombre                  VARCHAR(100) NOT NULL UNIQUE,
    descripcion             TEXT,
    dificultad_produccion   tipo_dificultad NOT NULL DEFAULT 'Media',
    tiempo_produccion_horas INT NOT NULL DEFAULT 0 CHECK (tiempo_produccion_horas >= 0),
    habilitado              BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE producto (
    id_producto      SERIAL PRIMARY KEY,
    id_tipo_producto INT NOT NULL,
    nombre           VARCHAR(150) NOT NULL,
    linea            VARCHAR(50) NOT NULL,
    descripcion      TEXT,
    precio_base      DECIMAL(12, 2) NOT NULL DEFAULT 0.00 CHECK (precio_base >= 0),
    moneda           VARCHAR(3) NOT NULL DEFAULT 'BOB',
    habilitado       BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT fk_producto_tipo FOREIGN KEY (id_tipo_producto)
        REFERENCES tipo_producto (id_tipo_producto),
    CONSTRAINT ck_producto_linea CHECK (linea IN ('Estándar', 'Premium', 'Élite'))
);

CREATE TABLE variante_producto (
    id_variante SERIAL PRIMARY KEY,
    id_producto INT NOT NULL,
    talla       VARCHAR(10) NOT NULL,
    color_base  VARCHAR(50) NOT NULL,
    sobreprecio DECIMAL(12, 2) NOT NULL DEFAULT 0.00 CHECK (sobreprecio >= 0),
    habilitado  BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT fk_variante_producto FOREIGN KEY (id_producto)
        REFERENCES producto (id_producto) ON DELETE CASCADE,
    CONSTRAINT uk_variante UNIQUE (id_producto, talla, color_base)
);

-- =====================================================================
-- 4) COMERCIAL: COTIZACIONES Y PEDIDOS
-- =====================================================================

CREATE TABLE cotizacion (
    id_cotizacion  SERIAL PRIMARY KEY,
    nro_proforma   VARCHAR(30) NOT NULL UNIQUE,
    id_cliente     INT NOT NULL,
    id_asesor      INT NOT NULL,
    fecha_emision  TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    detalle_pedido TEXT NOT NULL,
    total          DECIMAL(12, 2) NOT NULL DEFAULT 0.00 CHECK (total >= 0),
    moneda         VARCHAR(3) NOT NULL DEFAULT 'BOB',
    tipo_cambio    DECIMAL(8, 4) NOT NULL DEFAULT 1.0000 CHECK (tipo_cambio > 0),
    enlace_pdf_url TEXT,
    CONSTRAINT fk_cotizacion_cliente FOREIGN KEY (id_cliente) REFERENCES cliente (id_cliente),
    CONSTRAINT fk_cotizacion_asesor FOREIGN KEY (id_asesor) REFERENCES empleado (id_empleado)
);

CREATE TABLE pedido (
    id_pedido               SERIAL PRIMARY KEY,
    nro_hoja                VARCHAR(30) NOT NULL UNIQUE,
    id_cliente               INT NOT NULL,
    id_asesor                INT NOT NULL,
    linea                    VARCHAR(50) NOT NULL,
    fecha_ingreso            TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    fecha_entrega_estimada   DATE NOT NULL,
    total_pedido             DECIMAL(12, 2) NOT NULL DEFAULT 0.00 CHECK (total_pedido >= 0),
    monto_anticipo           DECIMAL(12, 2) NOT NULL DEFAULT 0.00 CHECK (monto_anticipo >= 0),
    saldo_pendiente          DECIMAL(12, 2) GENERATED ALWAYS AS (total_pedido - monto_anticipo) STORED,
    moneda                   VARCHAR(3) NOT NULL DEFAULT 'BOB',
    estado_pago              estado_pago_enum NOT NULL DEFAULT 'Pendiente',
    estado_pedido            estado_pedido_enum NOT NULL DEFAULT 'Registrado',
    prendas_a_entregar       INT NOT NULL CHECK (prendas_a_entregar > 0),
    observaciones            TEXT,
    fecha_ultimo_estado      TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_pedido_cliente FOREIGN KEY (id_cliente) REFERENCES cliente (id_cliente),
    CONSTRAINT fk_pedido_asesor FOREIGN KEY (id_asesor) REFERENCES empleado (id_empleado),
    CONSTRAINT ck_pedido_linea CHECK (linea IN ('Estándar', 'Premium', 'Élite')),
    CONSTRAINT ck_pedido_anticipo CHECK (monto_anticipo <= total_pedido)
);

CREATE TABLE detalle_pedido (
    id_detalle_pedido SERIAL PRIMARY KEY,
    id_pedido         INT NOT NULL,
    id_variante       INT NOT NULL,
    cantidad          INT NOT NULL CHECK (cantidad > 0),
    precio_unitario   DECIMAL(12, 2) NOT NULL CHECK (precio_unitario >= 0),
    subtotal          DECIMAL(12, 2) GENERATED ALWAYS AS (cantidad * precio_unitario) STORED,
    CONSTRAINT fk_detalle_pedido_padre FOREIGN KEY (id_pedido)
        REFERENCES pedido (id_pedido) ON DELETE CASCADE,
    CONSTRAINT fk_detalle_pedido_variante FOREIGN KEY (id_variante)
        REFERENCES variante_producto (id_variante)
);

CREATE TABLE detalle_pedido_item (
    id_item               SERIAL PRIMARY KEY,
    id_detalle_pedido     INT NOT NULL,
    numero_dorsal         INT,
    nombre_personalizado  VARCHAR(100),
    observacion           TEXT,
    CONSTRAINT fk_item_detalle FOREIGN KEY (id_detalle_pedido)
        REFERENCES detalle_pedido (id_detalle_pedido) ON DELETE CASCADE
);

CREATE TABLE pago (
    id_pago              SERIAL PRIMARY KEY,
    id_pedido            INT NOT NULL,
    monto_pagado         DECIMAL(12, 2) NOT NULL CHECK (monto_pagado > 0),
    moneda               VARCHAR(3) NOT NULL DEFAULT 'BOB',
    tipo_pago            VARCHAR(50) NOT NULL,
    metodo_pago          VARCHAR(50) NOT NULL,
    comprobante_url      TEXT,
    nro_comprobante_qr   VARCHAR(100),
    estado_confirmacion  estado_confirmacion_pago NOT NULL DEFAULT 'Pendiente',
    fecha_pago           TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_pago_pedido FOREIGN KEY (id_pedido) REFERENCES pedido (id_pedido),
    CONSTRAINT ck_pago_metodo CHECK (metodo_pago IN ('Efectivo', 'QR'))
);

CREATE TABLE factura (
    id_factura       SERIAL PRIMARY KEY,
    id_pedido        INT NOT NULL UNIQUE,
    nro_factura      VARCHAR(50) NOT NULL UNIQUE,
    cuf              VARCHAR(100) NOT NULL UNIQUE,
    nit_razon_social VARCHAR(150) NOT NULL,
    monto_total      DECIMAL(12, 2) NOT NULL CHECK (monto_total >= 0),
    moneda           VARCHAR(3) NOT NULL DEFAULT 'BOB',
    fecha_emision    TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    estado           estado_factura_enum NOT NULL DEFAULT 'Emitida',
    CONSTRAINT fk_factura_pedido FOREIGN KEY (id_pedido) REFERENCES pedido (id_pedido)
);

-- =====================================================================
-- 5) DISEÑO Y PRODUCCIÓN
-- =====================================================================

CREATE TABLE diseno (
    id_diseno               SERIAL PRIMARY KEY,
    nro_diseno              VARCHAR(30) NOT NULL UNIQUE,
    id_pedido               INT NOT NULL UNIQUE,
    id_disenador            INT NOT NULL,
    archivo_muestra_url     TEXT,
    estado_diseno           estado_diseno_enum NOT NULL DEFAULT 'Pendiente',
    fecha_asignacion        TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    fecha_trabajo           TIMESTAMPTZ,
    fecha_aprobacion        TIMESTAMPTZ,
    tiempo_respuesta_horas  DECIMAL(8, 2),
    CONSTRAINT fk_diseno_pedido FOREIGN KEY (id_pedido) REFERENCES pedido (id_pedido),
    CONSTRAINT fk_diseno_empleado FOREIGN KEY (id_disenador) REFERENCES empleado (id_empleado)
);

CREATE TABLE seguimiento_produccion (
    id_seguimiento            SERIAL PRIMARY KEY,
    id_pedido                 INT NOT NULL,
    etapa_produccion          etapa_produccion_enum NOT NULL,
    id_empleado_responsable   INT NOT NULL,
    fecha_inicio               TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    fecha_fin                  TIMESTAMPTZ,
    horas_reales                DECIMAL(8, 2),
    estado_etapa                estado_etapa_enum NOT NULL DEFAULT 'En Proceso',
    observaciones                TEXT,
    fecha_ultima_etapa           TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_seguimiento_pedido FOREIGN KEY (id_pedido) REFERENCES pedido (id_pedido),
    CONSTRAINT fk_seguimiento_empleado FOREIGN KEY (id_empleado_responsable)
        REFERENCES empleado (id_empleado)
);

CREATE TABLE reposicion (
    id_reposicion         SERIAL PRIMARY KEY,
    id_pedido             INT NOT NULL,
    id_producto           INT NOT NULL,
    id_empleado_reporta   INT NOT NULL,
    area_responsable      VARCHAR(50) NOT NULL,
    etapa_falla           VARCHAR(50) NOT NULL,
    cantidad               INT NOT NULL CHECK (cantidad > 0),
    detalle_fallo           TEXT NOT NULL,
    foto_evidencia_url       TEXT,
    costo_estimado           DECIMAL(12, 2) NOT NULL DEFAULT 0.00 CHECK (costo_estimado >= 0),
    moneda                   VARCHAR(3) NOT NULL DEFAULT 'BOB',
    estado                   estado_reposicion_enum NOT NULL DEFAULT 'Pendiente',
    fecha_reporte             TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_reposicion_pedido FOREIGN KEY (id_pedido) REFERENCES pedido (id_pedido),
    CONSTRAINT fk_reposicion_producto FOREIGN KEY (id_producto) REFERENCES producto (id_producto),
    CONSTRAINT fk_reposicion_empleado FOREIGN KEY (id_empleado_reporta)
        REFERENCES empleado (id_empleado)
);

-- =====================================================================
-- 6) INVENTARIO Y COMPRAS
-- =====================================================================

CREATE TABLE proveedor (
    id_proveedor SERIAL PRIMARY KEY,
    nombre       VARCHAR(150) NOT NULL,
    contacto     VARCHAR(100),
    telefono     VARCHAR(30),
    email        VARCHAR(100),
    habilitado   BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE insumo (
    id_insumo             SERIAL PRIMARY KEY,
    codigo_sku            VARCHAR(50) NOT NULL UNIQUE,
    nombre                VARCHAR(150) NOT NULL,
    categoria             VARCHAR(50) NOT NULL,
    unidad_medida         VARCHAR(20) NOT NULL,
    stock_inicial         DECIMAL(12, 2) NOT NULL DEFAULT 0.00 CHECK (stock_inicial >= 0),
    existencias_actuales  DECIMAL(12, 2) NOT NULL DEFAULT 0.00 CHECK (existencias_actuales >= 0),
    stock_minimo          DECIMAL(12, 2) NOT NULL DEFAULT 0.00 CHECK (stock_minimo >= 0),
    ultima_actualizacion  TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    detalles              TEXT
);

CREATE TABLE ficha_tecnica (
    id_ficha_tecnica            SERIAL PRIMARY KEY,
    id_producto                 INT NOT NULL,
    id_insumo                   INT NOT NULL,
    cantidad_estimada           DECIMAL(10, 4) NOT NULL CHECK (cantidad_estimada > 0),
    merma_permitida_porcentaje  DECIMAL(5, 2) NOT NULL DEFAULT 0.00
        CHECK (merma_permitida_porcentaje >= 0 AND merma_permitida_porcentaje <= 100),
    observaciones                TEXT,
    CONSTRAINT fk_ficha_producto FOREIGN KEY (id_producto)
        REFERENCES producto (id_producto) ON DELETE CASCADE,
    CONSTRAINT fk_ficha_insumo FOREIGN KEY (id_insumo) REFERENCES insumo (id_insumo),
    CONSTRAINT uk_producto_insumo UNIQUE (id_producto, id_insumo)
);

CREATE TABLE stock_producto (
    id_stock_producto    SERIAL PRIMARY KEY,
    id_producto           INT NOT NULL,
    id_pedido_origen       INT,
    tipo_almacen             tipo_almacen_enum NOT NULL DEFAULT 'Sobrante de Producción',
    cantidad                 INT NOT NULL CHECK (cantidad > 0),
    esta_personalizado       BOOLEAN NOT NULL DEFAULT FALSE,
    precio_remate             DECIMAL(12, 2) NOT NULL DEFAULT 0.00 CHECK (precio_remate >= 0),
    moneda                   VARCHAR(3) NOT NULL DEFAULT 'BOB',
    ubicacion_almacen         VARCHAR(100),
    motivo_ingreso             TEXT,
    fecha_ingreso               TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_stock_prod_producto FOREIGN KEY (id_producto) REFERENCES producto (id_producto),
    CONSTRAINT fk_stock_prod_pedido FOREIGN KEY (id_pedido_origen)
        REFERENCES pedido (id_pedido) ON DELETE SET NULL
);

CREATE TABLE compra (
    id_compra            SERIAL PRIMARY KEY,
    id_proveedor          INT NOT NULL,
    registrado_por         INT NOT NULL,
    fecha_compra           TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    total_compra             DECIMAL(12, 2) NOT NULL DEFAULT 0.00 CHECK (total_compra >= 0),
    moneda                   VARCHAR(3) NOT NULL DEFAULT 'BOB',
    tipo_cambio               DECIMAL(8, 4) NOT NULL DEFAULT 1.0000 CHECK (tipo_cambio > 0),
    referencia_factura         VARCHAR(50),
    CONSTRAINT fk_compra_proveedor FOREIGN KEY (id_proveedor) REFERENCES proveedor (id_proveedor),
    CONSTRAINT fk_compra_usuario FOREIGN KEY (registrado_por) REFERENCES usuario (id_usuario)
);

CREATE TABLE detalle_compra (
    id_detalle_compra   SERIAL PRIMARY KEY,
    id_compra             INT NOT NULL,
    id_insumo               INT NOT NULL,
    cantidad                 DECIMAL(12, 2) NOT NULL CHECK (cantidad > 0),
    costo_unitario           DECIMAL(12, 2) NOT NULL CHECK (costo_unitario >= 0),
    subtotal                 DECIMAL(12, 2) GENERATED ALWAYS AS (cantidad * costo_unitario) STORED,
    CONSTRAINT fk_detcompra_compra FOREIGN KEY (id_compra)
        REFERENCES compra (id_compra) ON DELETE CASCADE,
    CONSTRAINT fk_detcompra_insumo FOREIGN KEY (id_insumo) REFERENCES insumo (id_insumo)
);

CREATE TABLE movimiento_inventario (
    id_movimiento             SERIAL PRIMARY KEY,
    id_insumo                   INT NOT NULL,
    id_usuario_solicitante       INT NOT NULL,
    tipo_movimiento               tipo_movimiento_enum NOT NULL,
    cantidad                     DECIMAL(12, 2) NOT NULL CHECK (cantidad > 0),
    observaciones                 TEXT,
    fecha_hora                     TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_mov_insumo FOREIGN KEY (id_insumo) REFERENCES insumo (id_insumo),
    CONSTRAINT fk_mov_usuario FOREIGN KEY (id_usuario_solicitante) REFERENCES usuario (id_usuario)
);

-- =====================================================================
-- 7) DESPACHO Y AUDITORÍA
-- =====================================================================

CREATE TABLE despacho_agenda (
    id_agenda                 SERIAL PRIMARY KEY,
    id_pedido                   INT NOT NULL UNIQUE,
    id_usuario_registra           INT NOT NULL,
    tipo_entrega                   tipo_entrega_enum NOT NULL DEFAULT 'Retiro en Almacén',
    empresa_transporte             VARCHAR(100),
    ciudad_destino                 VARCHAR(100) NOT NULL,
    direccion_destino               TEXT NOT NULL,
    fecha_programada                 TIMESTAMPTZ NOT NULL,
    fecha_entregado                   TIMESTAMPTZ,
    semana_agenda                     VARCHAR(20),
    dia_semana                         VARCHAR(15),
    estado_despacho                     estado_despacho_enum NOT NULL DEFAULT 'Programado',
    observaciones_finales                 TEXT,
    CONSTRAINT fk_despacho_pedido FOREIGN KEY (id_pedido) REFERENCES pedido (id_pedido),
    CONSTRAINT fk_despacho_usuario FOREIGN KEY (id_usuario_registra) REFERENCES usuario (id_usuario)
);

CREATE TABLE bitacora (
    id_bitacora       BIGSERIAL PRIMARY KEY,
    id_usuario         INT,
    tabla_afectada       VARCHAR(50) NOT NULL,
    registro_afectado     INT NOT NULL,
    accion                 VARCHAR(20) NOT NULL,
    datos_anteriores         JSONB,
    datos_nuevos             JSONB,
    fecha_evento               TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_bitacora_usuario FOREIGN KEY (id_usuario)
        REFERENCES usuario (id_usuario) ON DELETE SET NULL,
    CONSTRAINT ck_bitacora_accion CHECK (accion IN ('INSERT', 'UPDATE', 'DELETE', 'ALERTA'))
);

-- =====================================================================
-- 8) ÍNDICES DE RENDIMIENTO
-- =====================================================================

CREATE INDEX idx_cliente_ciudad ON cliente (ciudad);

CREATE INDEX idx_pedido_cliente ON pedido (id_cliente);
CREATE INDEX idx_pedido_asesor ON pedido (id_asesor);
CREATE INDEX idx_pedido_estado ON pedido (estado_pedido);
CREATE INDEX idx_pedido_fecha_ingreso ON pedido (fecha_ingreso);
CREATE INDEX idx_pedido_fecha_entrega ON pedido (fecha_entrega_estimada);
CREATE INDEX idx_pedido_fecha_ultimo_estado ON pedido (fecha_ultimo_estado)
    WHERE estado_pedido NOT IN ('Entregado', 'Cancelado');

CREATE INDEX idx_detalle_pedido_pedido ON detalle_pedido (id_pedido);
CREATE INDEX idx_detalle_pedido_variante ON detalle_pedido (id_variante);
CREATE INDEX idx_detalle_pedido_item_detalle ON detalle_pedido_item (id_detalle_pedido);

CREATE INDEX idx_cotizacion_cliente ON cotizacion (id_cliente);
CREATE INDEX idx_cotizacion_asesor ON cotizacion (id_asesor);

CREATE INDEX idx_pago_pedido ON pago (id_pedido);
CREATE INDEX idx_pago_estado_confirmacion ON pago (estado_confirmacion);

CREATE INDEX idx_diseno_disenador ON diseno (id_disenador);
CREATE INDEX idx_diseno_estado ON diseno (estado_diseno);

CREATE INDEX idx_seguimiento_pedido ON seguimiento_produccion (id_pedido);
CREATE INDEX idx_seguimiento_empleado ON seguimiento_produccion (id_empleado_responsable);
CREATE INDEX idx_seguimiento_estado_etapa ON seguimiento_produccion (estado_etapa);

CREATE INDEX idx_reposicion_pedido ON reposicion (id_pedido);
CREATE INDEX idx_reposicion_estado ON reposicion (estado);

CREATE INDEX idx_insumo_stock_bajo ON insumo (id_insumo)
    WHERE existencias_actuales <= stock_minimo;
CREATE INDEX idx_movimiento_insumo ON movimiento_inventario (id_insumo);
CREATE INDEX idx_movimiento_fecha ON movimiento_inventario (fecha_hora);

CREATE INDEX idx_compra_proveedor ON compra (id_proveedor);
CREATE INDEX idx_detalle_compra_compra ON detalle_compra (id_compra);
CREATE INDEX idx_detalle_compra_insumo ON detalle_compra (id_insumo);

CREATE INDEX idx_stock_producto_producto ON stock_producto (id_producto);

CREATE INDEX idx_ficha_tecnica_producto ON ficha_tecnica (id_producto);
CREATE INDEX idx_ficha_tecnica_insumo ON ficha_tecnica (id_insumo);

CREATE INDEX idx_despacho_fecha_programada ON despacho_agenda (fecha_programada);
CREATE INDEX idx_despacho_estado ON despacho_agenda (estado_despacho);

CREATE INDEX idx_bitacora_tabla_registro ON bitacora (tabla_afectada, registro_afectado);
CREATE INDEX idx_bitacora_fecha ON bitacora (fecha_evento);
CREATE INDEX idx_bitacora_usuario ON bitacora (id_usuario);

CREATE INDEX idx_producto_tipo ON producto (id_tipo_producto);
CREATE INDEX idx_producto_linea ON producto (linea);
CREATE INDEX idx_variante_producto ON variante_producto (id_producto);

CREATE INDEX idx_empleado_area ON empleado (area_responsable);
