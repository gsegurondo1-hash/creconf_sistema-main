-- =====================================================================
-- CRECONF - V18__tipos_de_pago_comprobantes_y_factura.sql
-- =====================================================================
-- Observaciones de la empresa sobre Pagos y Factura (Fase 3.2):
--
--  1. tipo_pago pasa de texto libre a un ENUM con los 6 tipos que usa la
--     empresa. Los pagos que ya existian se convierten asi (aprobado):
--        'Pago Total'   -> 'Pago total'
--        'Saldo'        -> 'Cancelación del saldo restante'
--        'Pago Parcial' -> 'Amortización del saldo'
--        'Anticipo'     -> segun su porcentaje sobre el total del pedido:
--                            menos de 50%  -> 'Anticipo de diseño'
--                            50% exacto    -> 'Anticipo del 50%'
--                            mas de 50%    -> 'Anticipo superior al 50%'
--        cualquier otro valor -> 'Amortización del saldo' (no deberia haber)
--  2. porcentaje_del_total: el % que representa el pago sobre el total
--     del pedido en el momento del pago (lo calcula la aplicacion).
--  3. detalle: texto libre del pago.
--  4. archivo: metadatos de archivos subidos (comprobantes y, mas
--     adelante, pautas, muestras y listas). El contenido vive en una
--     carpeta local (desarrollo) o en Supabase Storage (produccion).
--     pago.id_archivo_comprobante apunta a la imagen del comprobante.
--     comprobante_url se conserva para los pagos viejos que tenian link.
--  5. factura.descripcion: "Descripcion de lo facturado", se imprime.
--  6. procesar_pago se rehace para el ENUM (misma firma).
-- =====================================================================

-- 1) Tipos de pago --------------------------------------------------------
CREATE TYPE tipo_pago_enum AS ENUM (
    'Anticipo de diseño',
    'Anticipo del 50%',
    'Amortización del saldo',
    'Cancelación del saldo restante',
    'Pago total',
    'Anticipo superior al 50%'
);

ALTER TABLE pago ADD COLUMN porcentaje_del_total NUMERIC(6, 2);
ALTER TABLE pago ADD COLUMN tipo_pago_nuevo tipo_pago_enum;

UPDATE pago pg
SET porcentaje_del_total = round(pg.monto_pagado * 100 / NULLIF(pd.total_pedido, 0), 2)
FROM pedido pd
WHERE pd.id_pedido = pg.id_pedido;

UPDATE pago
SET tipo_pago_nuevo = (CASE
        WHEN tipo_pago = 'Pago Total'   THEN 'Pago total'
        WHEN tipo_pago = 'Saldo'        THEN 'Cancelación del saldo restante'
        WHEN tipo_pago = 'Pago Parcial' THEN 'Amortización del saldo'
        WHEN tipo_pago = 'Anticipo' AND porcentaje_del_total < 50  THEN 'Anticipo de diseño'
        WHEN tipo_pago = 'Anticipo' AND porcentaje_del_total = 50  THEN 'Anticipo del 50%'
        WHEN tipo_pago = 'Anticipo' AND porcentaje_del_total > 50  THEN 'Anticipo superior al 50%'
        WHEN tipo_pago = 'Anticipo'     THEN 'Anticipo de diseño'
        ELSE 'Amortización del saldo'
    END)::tipo_pago_enum;

ALTER TABLE pago DROP COLUMN tipo_pago;
ALTER TABLE pago RENAME COLUMN tipo_pago_nuevo TO tipo_pago;
ALTER TABLE pago ALTER COLUMN tipo_pago SET NOT NULL;

ALTER TABLE pago ADD CONSTRAINT chk_pago_porcentaje
    CHECK (porcentaje_del_total IS NULL OR (porcentaje_del_total > 0 AND porcentaje_del_total <= 100));

-- 3) Detalle del pago -----------------------------------------------------
ALTER TABLE pago ADD COLUMN detalle TEXT;

-- 4) Archivos subidos -----------------------------------------------------
CREATE TABLE archivo (
    id_archivo       SERIAL PRIMARY KEY,
    clave            VARCHAR(300) NOT NULL UNIQUE,      -- ruta dentro de la carpeta o del bucket
    proveedor        VARCHAR(20)  NOT NULL CHECK (proveedor IN ('local', 'supabase')),
    nombre_original  VARCHAR(200),
    tipo_mime        VARCHAR(100) NOT NULL,
    tamano_bytes     BIGINT       NOT NULL CHECK (tamano_bytes > 0),
    subido_por       INT REFERENCES usuario (id_usuario),
    fecha_subida     TIMESTAMPTZ  NOT NULL DEFAULT now()
);

ALTER TABLE pago ADD COLUMN id_archivo_comprobante INT REFERENCES archivo (id_archivo);

-- 5) Descripcion de lo facturado ------------------------------------------
ALTER TABLE factura ADD COLUMN descripcion TEXT;

-- 6) procesar_pago con el ENUM (misma firma: se reemplaza) ----------------
CREATE OR REPLACE PROCEDURE procesar_pago(
    p_id_pedido           INT,
    p_monto               DECIMAL,
    p_tipo_pago           VARCHAR,
    p_metodo_pago         VARCHAR,
    p_comprobante_url     TEXT DEFAULT NULL,
    p_nro_comprobante_qr  VARCHAR DEFAULT NULL
)
LANGUAGE plpgsql
AS $$
BEGIN
    INSERT INTO pago (
        id_pedido, monto_pagado, tipo_pago, metodo_pago,
        comprobante_url, nro_comprobante_qr, estado_confirmacion, porcentaje_del_total
    ) VALUES (
        p_id_pedido, p_monto, p_tipo_pago::tipo_pago_enum, p_metodo_pago,
        p_comprobante_url, p_nro_comprobante_qr,
        (CASE WHEN p_metodo_pago = 'Efectivo' THEN 'Verificado' ELSE 'Pendiente' END)::estado_confirmacion_pago,
        (SELECT round(p_monto * 100 / NULLIF(total_pedido, 0), 2) FROM pedido WHERE id_pedido = p_id_pedido)
    );
END;
$$;
