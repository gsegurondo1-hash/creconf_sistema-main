-- =====================================================================
-- CRECONF - V21__diseno_pautas_muestras_y_notificaciones.sql
-- =====================================================================
-- Fase 3.4 (Diseño):
--
--  1. Pautas del diseño en dos apartados:
--       diseno.pautas_texto   referencias escritas por el asesor
--       diseno_pauta_imagen   imagenes de referencia (varias)
--  2. Muestra como IMAGEN (no link): diseno_muestra guarda cada version
--     que carga el diseñador (v1, v2... una por revision del cliente) y
--     diseno.id_archivo_muestra apunta a la ultima. archivo_muestra_url
--     queda para los diseños anteriores que tenian link.
--  3. notificacion: avisos para una persona (por ejemplo "el diseñador
--     cargo la muestra" para el asesor del pedido). Se leen en la campana
--     de la barra superior.
-- =====================================================================

ALTER TABLE diseno
    ADD COLUMN pautas_texto       TEXT,
    ADD COLUMN id_archivo_muestra INT REFERENCES archivo (id_archivo);

CREATE TABLE diseno_pauta_imagen (
    id_pauta_imagen SERIAL PRIMARY KEY,
    id_diseno       INT NOT NULL REFERENCES diseno (id_diseno) ON DELETE CASCADE,
    id_archivo      INT NOT NULL REFERENCES archivo (id_archivo),
    subida_por      INT REFERENCES usuario (id_usuario),
    fecha           TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_diseno_pauta_imagen ON diseno_pauta_imagen (id_diseno);

CREATE TABLE diseno_muestra (
    id_muestra  SERIAL PRIMARY KEY,
    id_diseno   INT NOT NULL REFERENCES diseno (id_diseno) ON DELETE CASCADE,
    version     INT NOT NULL CHECK (version > 0),
    id_archivo  INT NOT NULL REFERENCES archivo (id_archivo),
    comentario  TEXT,
    subida_por  INT REFERENCES usuario (id_usuario),
    fecha       TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_diseno_muestra_version UNIQUE (id_diseno, version)
);

CREATE TABLE notificacion (
    id_notificacion SERIAL PRIMARY KEY,
    id_usuario      INT NOT NULL REFERENCES usuario (id_usuario),
    tipo            VARCHAR(30)  NOT NULL,
    titulo          VARCHAR(150) NOT NULL,
    mensaje         TEXT,
    ruta            VARCHAR(200),            -- pantalla de la app a la que lleva (por ejemplo "pedidos/12")
    leida           BOOLEAN NOT NULL DEFAULT FALSE,
    fecha           TIMESTAMPTZ NOT NULL DEFAULT now(),
    fecha_leida     TIMESTAMPTZ
);
CREATE INDEX idx_notificacion_pendientes ON notificacion (id_usuario, fecha DESC) WHERE NOT leida;
