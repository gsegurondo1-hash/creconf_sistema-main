-- =====================================================================
-- CRECONF - V31__asistencia.sql  (Sexto ciclo, CU32 Controlar asistencia de empleados)
--
-- Una fila por empleado y dia: hora de entrada y, al terminar la jornada, hora de salida.
-- Las horas trabajadas se calculan (salida - entrada), no se guardan. Todo cambio queda en la
-- bitacora por trigger (con el autor de la conexion, ver V29). RLS activado (regla de V27).
-- =====================================================================

SET LOCAL lock_timeout = '30s';

CREATE TABLE asistencia (
    id_asistencia        SERIAL PRIMARY KEY,
    id_empleado          INT         NOT NULL REFERENCES empleado (id_empleado),
    fecha                DATE        NOT NULL,
    hora_entrada         TIMESTAMPTZ NOT NULL,
    hora_salida          TIMESTAMPTZ,
    observacion          TEXT,
    id_usuario_registra  INT         NOT NULL REFERENCES usuario (id_usuario),
    CONSTRAINT uq_asistencia_empleado_fecha UNIQUE (id_empleado, fecha),
    CONSTRAINT chk_asistencia_salida CHECK (hora_salida IS NULL OR hora_salida > hora_entrada)
);

CREATE INDEX idx_asistencia_fecha ON asistencia (fecha);
CREATE INDEX idx_asistencia_usuario_registra ON asistencia (id_usuario_registra);
-- las entradas aun sin salida (las que hay que cerrar)
CREATE INDEX idx_asistencia_abiertas ON asistencia (fecha) WHERE hora_salida IS NULL;

ALTER TABLE asistencia ENABLE ROW LEVEL SECURITY;

CREATE TRIGGER trg_bitacora_asistencia
    AFTER INSERT OR UPDATE OR DELETE ON asistencia
    FOR EACH ROW EXECUTE FUNCTION registrar_bitacora('id_asistencia');
