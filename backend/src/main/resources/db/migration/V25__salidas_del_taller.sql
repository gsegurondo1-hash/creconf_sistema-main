-- =====================================================================
-- CRECONF - V25__salidas_del_taller.sql
-- =====================================================================
-- Fase 3.7 (Salidas del taller): todo lo que sale del taller y debe
-- volver: muestras, tallajes prestados a clientes y otros. Reemplaza la
-- planilla "Respaldo tallajes - muestras prestadas", COD. 140503.
--
--  salida_taller: fecha y hora de salida, cliente, asesor, encargado,
--     fecha comprometida de devolucion y, al volver, fecha y hora de
--     devolucion con constancia de quien recibe.
--  salida_taller_detalle: prendas o tallas por molde (Hombre/Mujer/Niño).
--
--  El estado no se guarda: se calcula con la fecha de hoy
--  (Fuera, Vence hoy, Vencido, Devuelto).
-- =====================================================================

CREATE TABLE salida_taller (
    id_salida           SERIAL PRIMARY KEY,
    nro_salida          VARCHAR(20)  NOT NULL UNIQUE,                 -- SAL-2026-0001
    tipo                VARCHAR(20)  NOT NULL CHECK (tipo IN ('Muestra', 'Tallaje', 'Otro')),
    fecha_salida        TIMESTAMPTZ  NOT NULL,
    id_cliente          INT REFERENCES cliente (id_cliente),
    id_asesor           INT REFERENCES empleado (id_empleado),
    id_encargado        INT          NOT NULL REFERENCES empleado (id_empleado),
    descripcion         TEXT,
    observacion         TEXT,
    fecha_compromiso    DATE         NOT NULL,
    id_usuario_registra INT          NOT NULL REFERENCES usuario (id_usuario),
    -- devolucion
    fecha_devolucion    TIMESTAMPTZ,
    id_empleado_recibe  INT REFERENCES empleado (id_empleado),
    devuelto_por        VARCHAR(150),
    observacion_devolucion TEXT,
    CONSTRAINT ck_salida_devolucion CHECK (fecha_devolucion IS NULL
        OR (id_empleado_recibe IS NOT NULL AND fecha_devolucion >= fecha_salida)),
    CONSTRAINT ck_salida_compromiso CHECK (fecha_compromiso >= CAST(fecha_salida AT TIME ZONE 'America/La_Paz' AS DATE)),
    -- muestras y tallajes se prestan a un cliente
    CONSTRAINT ck_salida_cliente CHECK (tipo = 'Otro' OR id_cliente IS NOT NULL)
);
CREATE INDEX idx_salida_taller_pendientes ON salida_taller (fecha_compromiso) WHERE fecha_devolucion IS NULL;
CREATE INDEX idx_salida_taller_cliente ON salida_taller (id_cliente);

CREATE TABLE salida_taller_detalle (
    id_detalle SERIAL PRIMARY KEY,
    id_salida  INT          NOT NULL REFERENCES salida_taller (id_salida) ON DELETE CASCADE,
    molde      VARCHAR(10)  NOT NULL CHECK (molde IN ('Hombre', 'Mujer', 'Niño')),
    talla      VARCHAR(10)  NOT NULL,
    prenda     VARCHAR(80)  NOT NULL CHECK (btrim(prenda) <> ''),
    cantidad   INT          NOT NULL CHECK (cantidad > 0)
);
CREATE INDEX idx_salida_detalle_salida ON salida_taller_detalle (id_salida);
