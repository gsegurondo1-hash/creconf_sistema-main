-- =====================================================================
-- CRECONF - V20__proformas_promociones_y_alianzas.sql
-- =====================================================================
-- Fase 3.3b: proformas con lineas reales, promociones y alianzas.
--
--  1. cotizacion:
--       tipo               'Personalizado' (todo el portafolio, venta
--                          cruzada) | 'STRIVO' (prendas STRIVO por unidad)
--       subtotal           suma de las lineas
--       total_promociones  suma de las promociones (+ recargo / - descuento)
--       descuento_alianza  descuento del club aliado del cliente
--       id_alianza / alianza_aplicada_por: que alianza y quien la aplico
--     total = subtotal + total_promociones - descuento_alianza.
--     detalle_pedido (texto) se sigue llenando con el resumen; las
--     proformas anteriores a V20 solo tienen ese texto.
--  2. cotizacion_detalle: cada linea con precio base, ajuste por talla
--     y precio unitario final (el de catalogo o el negociado).
--  3. promocion: nombre, monto o porcentaje, descuento o recargo, por
--     prenda o por documento, y vigencia. Vencida, ya no se ofrece.
--  4. alianza: convenio con un club auspiciado (porcentaje sobre el
--     total). cliente.id_alianza: se asigna al cliente (queda quien y
--     cuando) y se aplica sola en sus proformas.
-- =====================================================================

-- 3) Promociones ----------------------------------------------------------------
CREATE TABLE promocion (
    id_promocion   SERIAL PRIMARY KEY,
    nombre         VARCHAR(120) NOT NULL,
    tipo_valor     VARCHAR(12)  NOT NULL CHECK (tipo_valor IN ('Monto', 'Porcentaje')),
    valor          NUMERIC(10, 2) NOT NULL CHECK (valor > 0),
    sentido        VARCHAR(10)  NOT NULL CHECK (sentido IN ('Descuento', 'Recargo')),
    aplica         VARCHAR(15)  NOT NULL CHECK (aplica IN ('Por prenda', 'Por documento')),
    vigente_desde  DATE NOT NULL,
    vigente_hasta  DATE NOT NULL,
    habilitada     BOOLEAN NOT NULL DEFAULT TRUE,
    creada_por     INT REFERENCES usuario (id_usuario),
    fecha_creacion TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT chk_promocion_vigencia CHECK (vigente_hasta >= vigente_desde),
    CONSTRAINT chk_promocion_porcentaje CHECK (tipo_valor <> 'Porcentaje' OR valor <= 100)
);

-- 4) Alianzas -------------------------------------------------------------------
CREATE TABLE alianza (
    id_alianza     SERIAL PRIMARY KEY,
    nombre         VARCHAR(150) NOT NULL UNIQUE,
    porcentaje     NUMERIC(5, 2) NOT NULL CHECK (porcentaje > 0 AND porcentaje <= 100),
    vigente_desde  DATE NOT NULL,
    vigente_hasta  DATE,
    observacion    TEXT,
    habilitada     BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT chk_alianza_vigencia CHECK (vigente_hasta IS NULL OR vigente_hasta >= vigente_desde)
);

ALTER TABLE cliente
    ADD COLUMN id_alianza            INT REFERENCES alianza (id_alianza),
    ADD COLUMN alianza_asignada_por  INT REFERENCES usuario (id_usuario),
    ADD COLUMN alianza_asignada_en   TIMESTAMPTZ;

-- 1) Proforma ---------------------------------------------------------------------
ALTER TABLE cotizacion
    ADD COLUMN tipo                 VARCHAR(15) NOT NULL DEFAULT 'Personalizado',
    ADD COLUMN subtotal             NUMERIC(12, 2),
    ADD COLUMN total_promociones    NUMERIC(12, 2) NOT NULL DEFAULT 0,
    ADD COLUMN descuento_alianza    NUMERIC(12, 2) NOT NULL DEFAULT 0 CHECK (descuento_alianza >= 0),
    ADD COLUMN id_alianza           INT REFERENCES alianza (id_alianza),
    ADD COLUMN porcentaje_alianza   NUMERIC(5, 2),
    ADD COLUMN alianza_aplicada_por INT REFERENCES usuario (id_usuario);

ALTER TABLE cotizacion ADD CONSTRAINT chk_cotizacion_tipo CHECK (tipo IN ('Personalizado', 'STRIVO'));
UPDATE cotizacion SET subtotal = total WHERE subtotal IS NULL;

-- 2) Lineas de la proforma -----------------------------------------------------------
CREATE TABLE cotizacion_detalle (
    id_detalle      SERIAL PRIMARY KEY,
    id_cotizacion   INT NOT NULL REFERENCES cotizacion (id_cotizacion) ON DELETE CASCADE,
    id_variante     INT NOT NULL REFERENCES variante_producto (id_variante),
    cantidad        INT NOT NULL CHECK (cantidad > 0),
    precio_base     NUMERIC(12, 2) NOT NULL,
    ajuste_talla    NUMERIC(12, 2) NOT NULL DEFAULT 0,
    precio_unitario NUMERIC(12, 2) NOT NULL CHECK (precio_unitario >= 0),
    negociado       BOOLEAN NOT NULL DEFAULT FALSE,
    subtotal        NUMERIC(12, 2) GENERATED ALWAYS AS (cantidad * precio_unitario) STORED
);

CREATE TABLE cotizacion_promocion (
    id_cotizacion_promocion SERIAL PRIMARY KEY,
    id_cotizacion INT NOT NULL REFERENCES cotizacion (id_cotizacion) ON DELETE CASCADE,
    id_promocion  INT NOT NULL REFERENCES promocion (id_promocion),
    monto         NUMERIC(12, 2) NOT NULL,   -- con signo: + recargo, - descuento
    CONSTRAINT uq_cotizacion_promocion UNIQUE (id_cotizacion, id_promocion)
);
