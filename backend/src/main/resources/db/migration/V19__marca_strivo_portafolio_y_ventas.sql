-- =====================================================================
-- CRECONF - V19__marca_strivo_portafolio_y_ventas.sql
-- =====================================================================
-- Fase 3.3a: catalogo con dos marcas, portafolio, precio por talla y
-- venta directa de STRIVO.
--
--  1. producto:
--       marca     'CRECONF' (uniformes a pedido) | 'STRIVO' (marca propia)
--       codigo    codigo del portafolio (COM-001...), unico, opcional
--       venta     'A pedido' (se confecciona para el cliente) |
--                 'Por unidad' (prenda STRIVO con stock, se vende suelta)
--       coleccion coleccion STRIVO (por ejemplo "1ra Exclusiva")
--     linea pasa a ser opcional (los combos generales y las prendas
--     STRIVO por unidad no tienen linea Estandar/Premium/Elite).
--  2. Precio por talla: variante.sobreprecio es un AJUSTE FIJO en Bs por
--     talla y color (puede ser negativo: tallas de niño -20). El precio
--     de una variante = precio_base + sobreprecio (la aplicacion valida
--     que no quede negativo). Se quita el trigger que escalaba el ajuste
--     al cambiar el precio base: con montos fijos daria precios raros.
--  3. Stock STRIVO por variante (talla + color), movido solo por
--     movimientos (como los insumos): trigger que suma/resta y no deja
--     el stock negativo.
--  4. Venta directa STRIVO por unidad, con pago unico.
--  5. Tipos de producto Combo y Servicio, y carga del portafolio
--     COM-001..COM-009 (solo si el codigo no existe). Cada uno con una
--     variante "Surtido / Según diseño" (las tallas van en la lista).
-- =====================================================================

-- 1) Producto -----------------------------------------------------------------
ALTER TABLE producto
    ADD COLUMN marca     VARCHAR(10) NOT NULL DEFAULT 'CRECONF',
    ADD COLUMN codigo    VARCHAR(20),
    ADD COLUMN venta     VARCHAR(12) NOT NULL DEFAULT 'A pedido',
    ADD COLUMN coleccion VARCHAR(80);

ALTER TABLE producto ADD CONSTRAINT chk_producto_marca CHECK (marca IN ('CRECONF', 'STRIVO'));
ALTER TABLE producto ADD CONSTRAINT chk_producto_venta CHECK (venta IN ('A pedido', 'Por unidad'));
ALTER TABLE producto ADD CONSTRAINT chk_producto_por_unidad_strivo CHECK (venta = 'A pedido' OR marca = 'STRIVO');
CREATE UNIQUE INDEX uq_producto_codigo ON producto (upper(codigo)) WHERE codigo IS NOT NULL;

ALTER TABLE producto ALTER COLUMN linea DROP NOT NULL;
ALTER TABLE producto DROP CONSTRAINT ck_producto_linea;
ALTER TABLE producto ADD CONSTRAINT ck_producto_linea
    CHECK (linea IS NULL OR linea IN ('Estándar', 'Premium', 'Élite'));

-- 2) Precio por talla: ajuste fijo ------------------------------------------------
ALTER TABLE variante_producto DROP CONSTRAINT variante_producto_sobreprecio_check;
DROP TRIGGER IF EXISTS trg_actualizar_precio_variantes ON producto;
DROP FUNCTION IF EXISTS actualizar_precio_producto();

-- 3) Stock STRIVO ---------------------------------------------------------------
CREATE TABLE stock_strivo (
    id_variante   INT PRIMARY KEY REFERENCES variante_producto (id_variante),
    cantidad      INT NOT NULL DEFAULT 0 CHECK (cantidad >= 0),
    stock_minimo  INT NOT NULL DEFAULT 0 CHECK (stock_minimo >= 0)
);

CREATE TABLE venta_strivo (
    id_venta               SERIAL PRIMARY KEY,
    nro_venta              VARCHAR(20) NOT NULL UNIQUE,
    id_cliente             INT REFERENCES cliente (id_cliente),
    id_vendedor            INT NOT NULL REFERENCES empleado (id_empleado),
    fecha_venta            TIMESTAMPTZ NOT NULL DEFAULT now(),
    total                  NUMERIC(12, 2) NOT NULL CHECK (total >= 0),
    metodo_pago            VARCHAR(20) NOT NULL CHECK (metodo_pago IN ('Efectivo', 'QR')),
    nro_comprobante_qr     VARCHAR(100),
    id_archivo_comprobante INT REFERENCES archivo (id_archivo),
    detalle                TEXT,
    estado                 VARCHAR(10) NOT NULL DEFAULT 'Pagada' CHECK (estado IN ('Pagada', 'Anulada')),
    motivo_anulacion       TEXT,
    fecha_anulacion        TIMESTAMPTZ,
    CONSTRAINT chk_venta_strivo_anulacion
        CHECK (estado <> 'Anulada' OR (motivo_anulacion IS NOT NULL AND fecha_anulacion IS NOT NULL)),
    CONSTRAINT chk_venta_strivo_qr CHECK (metodo_pago <> 'QR' OR nro_comprobante_qr IS NOT NULL)
);

CREATE TABLE venta_strivo_detalle (
    id_detalle      SERIAL PRIMARY KEY,
    id_venta        INT NOT NULL REFERENCES venta_strivo (id_venta) ON DELETE CASCADE,
    id_variante     INT NOT NULL REFERENCES variante_producto (id_variante),
    cantidad        INT NOT NULL CHECK (cantidad > 0),
    precio_unitario NUMERIC(12, 2) NOT NULL CHECK (precio_unitario >= 0),
    subtotal        NUMERIC(12, 2) GENERATED ALWAYS AS (cantidad * precio_unitario) STORED
);

CREATE TABLE movimiento_strivo (
    id_movimiento SERIAL PRIMARY KEY,
    id_variante   INT NOT NULL REFERENCES variante_producto (id_variante),
    tipo          VARCHAR(10) NOT NULL CHECK (tipo IN ('Entrada', 'Salida')),
    cantidad      INT NOT NULL CHECK (cantidad > 0),
    motivo        VARCHAR(200) NOT NULL,
    id_venta      INT REFERENCES venta_strivo (id_venta),
    id_usuario    INT REFERENCES usuario (id_usuario),
    fecha         TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_movimiento_strivo_variante ON movimiento_strivo (id_variante, fecha);

-- el stock solo cambia por movimientos; sin stock suficiente, la venta no pasa
CREATE OR REPLACE FUNCTION aplicar_movimiento_strivo()
RETURNS TRIGGER AS $$
DECLARE
    v_actual INT;
    v_nombre TEXT;
BEGIN
    INSERT INTO stock_strivo (id_variante, cantidad) VALUES (NEW.id_variante, 0)
    ON CONFLICT (id_variante) DO NOTHING;

    SELECT cantidad INTO v_actual FROM stock_strivo WHERE id_variante = NEW.id_variante FOR UPDATE;

    IF NEW.tipo = 'Salida' AND v_actual < NEW.cantidad THEN
        SELECT p.nombre || ' ' || v.talla || ' / ' || v.color_base INTO v_nombre
        FROM variante_producto v JOIN producto p ON p.id_producto = v.id_producto
        WHERE v.id_variante = NEW.id_variante;
        RAISE EXCEPTION 'No hay stock suficiente de %: hay % y se piden %', v_nombre, v_actual, NEW.cantidad;
    END IF;

    UPDATE stock_strivo
    SET cantidad = cantidad + (CASE WHEN NEW.tipo = 'Entrada' THEN NEW.cantidad ELSE -NEW.cantidad END)
    WHERE id_variante = NEW.id_variante;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_aplicar_movimiento_strivo
    AFTER INSERT ON movimiento_strivo
    FOR EACH ROW EXECUTE FUNCTION aplicar_movimiento_strivo();

-- 5) Tipos y portafolio -----------------------------------------------------------
INSERT INTO tipo_producto (nombre, descripcion, dificultad_produccion, tiempo_produccion_horas)
SELECT 'Combo', 'Combos del portafolio (varias prendas o accesorios juntos)', 'Media'::tipo_dificultad, 0
WHERE NOT EXISTS (SELECT 1 FROM tipo_producto WHERE nombre = 'Combo');

INSERT INTO tipo_producto (nombre, descripcion, dificultad_produccion, tiempo_produccion_horas)
SELECT 'Servicio', 'Recargos y servicios (no son prendas)', 'Baja'::tipo_dificultad, 0
WHERE NOT EXISTS (SELECT 1 FROM tipo_producto WHERE nombre = 'Servicio');

INSERT INTO producto (id_tipo_producto, nombre, linea, descripcion, precio_base, marca, codigo, venta)
SELECT (SELECT id_tipo_producto FROM tipo_producto WHERE nombre = x.tipo), x.nombre, x.linea, x.descripcion,
       x.precio, x.marca, x.codigo, 'A pedido'
FROM (VALUES
    ('COM-001', 'Combo gorra + lanyard',                                 NULL,       59.00,  'CRECONF', 'Combo',    'Gorra y lanyard personalizados'),
    ('COM-002', 'Combo STRIVO Completo Estándar + medias nacionales',    'Estándar', 225.00, 'STRIVO',  'Combo',    'Conjunto completo línea Estándar con medias nacionales'),
    ('COM-003', 'Combo STRIVO Completo Estándar + medias Lotto',         'Estándar', 240.00, 'STRIVO',  'Combo',    'Conjunto completo línea Estándar con medias Lotto'),
    ('COM-004', 'Combo STRIVO Completo Premium + medias nacionales',     'Premium',  255.00, 'STRIVO',  'Combo',    'Conjunto completo línea Premium con medias nacionales'),
    ('COM-005', 'Combo STRIVO Completo Premium + medias Lotto',          'Premium',  270.00, 'STRIVO',  'Combo',    'Conjunto completo línea Premium con medias Lotto'),
    ('COM-006', 'Combo STRIVO Completo Élite + medias nacionales',       'Élite',    325.00, 'STRIVO',  'Combo',    'Conjunto completo línea Élite con medias nacionales'),
    ('COM-007', 'Combo STRIVO Completo Élite + medias Lotto',            'Élite',    340.00, 'STRIVO',  'Combo',    'Conjunto completo línea Élite con medias Lotto'),
    ('COM-008', 'Combo Empresarial (polo + gorra + lanyard)',            NULL,       200.00, 'CRECONF', 'Combo',    'Polo, gorra y lanyard con la marca de la empresa'),
    ('COM-009', 'Promo flash 3 días hábiles',                            NULL,       15.00,  'CRECONF', 'Servicio', 'Recargo por entrega en 3 días hábiles')
) AS x (codigo, nombre, linea, precio, marca, tipo, descripcion)
WHERE NOT EXISTS (SELECT 1 FROM producto p WHERE upper(p.codigo) = x.codigo);

INSERT INTO variante_producto (id_producto, talla, color_base, sobreprecio)
SELECT p.id_producto, CASE WHEN p.codigo = 'COM-009' THEN 'Única' ELSE 'Surtido' END, 'Según diseño', 0
FROM producto p
WHERE p.codigo IN ('COM-001', 'COM-002', 'COM-003', 'COM-004', 'COM-005', 'COM-006', 'COM-007', 'COM-008', 'COM-009')
  AND NOT EXISTS (SELECT 1 FROM variante_producto v WHERE v.id_producto = p.id_producto);
