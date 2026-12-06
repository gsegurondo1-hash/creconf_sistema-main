-- =====================================================================
-- CRECONF - V24__flujo_de_areas_y_bajada_atc.sql
-- =====================================================================
-- Fase 3.6 (Produccion: control de calidad por areas):
--
--  1. area_taller: el flujo del taller (areas en orden, con meta de horas
--     por area). Lo edita solo el Administrador. Arranca con las mismas 5
--     etapas que se usaban hasta ahora.
--  2. pedido_area: el recorrido de cada pedido. Al ENTRAR a su primera
--     area el pedido copia el flujo vigente (asi los pedidos en curso
--     terminan con el flujo con que empezaron aunque luego se edite).
--     Control de calidad (rol Produccion) registra ENTRADA y SALIDA de
--     cada area; fecha y hora las pone el sistema.
--  3. bajada_atc: la entrega del taller a Atencion al Cliente (reemplaza
--     la planilla "Control de pedidos listos - ATC", COD. 140502): hora
--     de salida, si el pedido esta completo, quien entrega y quien recibe.
--     Si no esta completo no se baja y queda la observacion.
--
--  Los pedidos que ya estaban en produccion con las 5 etapas fijas
--  (seguimiento_produccion) terminan con ese flujo.
-- =====================================================================

-- 1) Areas del taller ------------------------------------------------
CREATE TABLE area_taller (
    id_area    SERIAL PRIMARY KEY,
    nombre     VARCHAR(60)  NOT NULL CHECK (btrim(nombre) <> ''),
    orden      INT          NOT NULL DEFAULT 100,
    meta_horas NUMERIC(8,2) CHECK (meta_horas IS NULL OR meta_horas > 0),   -- sin meta = no se mide demora
    habilitado BOOLEAN      NOT NULL DEFAULT true
);
CREATE UNIQUE INDEX uq_area_taller_nombre ON area_taller (lower(nombre));

INSERT INTO area_taller (nombre, orden) VALUES
    ('Corte', 1), ('Impresión', 2), ('Confección', 3), ('Plancha', 4), ('Terminado', 5);

-- 2) Recorrido de cada pedido ----------------------------------------
CREATE TABLE pedido_area (
    id_pedido_area     SERIAL PRIMARY KEY,
    id_pedido          INT          NOT NULL REFERENCES pedido (id_pedido) ON DELETE CASCADE,
    id_area            INT          NOT NULL REFERENCES area_taller (id_area),
    orden              INT          NOT NULL CHECK (orden > 0),
    nombre_area        VARCHAR(60)  NOT NULL,          -- nombre al copiar el flujo
    entrada            TIMESTAMPTZ,
    salida             TIMESTAMPTZ,
    horas              NUMERIC(10,2),
    id_usuario_entrada INT REFERENCES usuario (id_usuario),
    id_usuario_salida  INT REFERENCES usuario (id_usuario),
    observacion        TEXT,
    CONSTRAINT uq_pedido_area_orden UNIQUE (id_pedido, orden),
    CONSTRAINT ck_pedido_area_salida CHECK (salida IS NULL OR (entrada IS NOT NULL AND salida >= entrada))
);
CREATE INDEX idx_pedido_area_pedido ON pedido_area (id_pedido);
CREATE INDEX idx_pedido_area_abiertas ON pedido_area (id_area) WHERE entrada IS NOT NULL AND salida IS NULL;

-- 3) Bajada a Atencion al Cliente ------------------------------------
CREATE TABLE bajada_atc (
    id_bajada          SERIAL PRIMARY KEY,
    id_pedido          INT          NOT NULL REFERENCES pedido (id_pedido) ON DELETE CASCADE,
    fecha              TIMESTAMPTZ  NOT NULL,
    completo           BOOLEAN      NOT NULL,
    prendas_contadas   INT CHECK (prendas_contadas IS NULL OR prendas_contadas >= 0),
    observacion        TEXT,
    id_usuario_entrega INT          NOT NULL REFERENCES usuario (id_usuario),
    id_empleado_recibe INT REFERENCES empleado (id_empleado),
    -- si no esta completo debe quedar el motivo; si se baja, alguien la recibe
    CONSTRAINT ck_bajada_incompleta_con_motivo CHECK (completo OR btrim(COALESCE(observacion, '')) <> ''),
    CONSTRAINT ck_bajada_completa_con_receptor CHECK (NOT completo OR id_empleado_recibe IS NOT NULL)
);
CREATE INDEX idx_bajada_atc_pedido ON bajada_atc (id_pedido);
CREATE UNIQUE INDEX uq_bajada_atc_completa ON bajada_atc (id_pedido) WHERE completo;
