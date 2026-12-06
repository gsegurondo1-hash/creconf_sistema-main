-- =====================================================================
-- CRECONF - V14__intentos_de_login_y_bloqueo.sql
-- =====================================================================
-- Limite de intentos de login con bloqueo temporal.
--
--  1. usuario recibe intentos_fallidos, bloqueado_hasta y ultimo_acceso.
--     La aplicacion los actualiza en cada intento de login.
--  2. La bitacora acepta la accion 'SEGURIDAD' para los eventos de
--     acceso (login correcto, login fallido, cuenta bloqueada,
--     desbloqueo). Los escribe la aplicacion; nunca llevan contraseñas.
--  3. El trigger de bitacora de usuario ya no registra los cambios que
--     SOLO tocan esas tres columnas (si no, cada login dejaria un
--     "UPDATE usuario" de ruido). Cualquier otro cambio se sigue
--     registrando igual que antes (y sin la contraseña, como en V9).
-- =====================================================================

-- 1) Columnas nuevas
ALTER TABLE usuario
    ADD COLUMN intentos_fallidos INT NOT NULL DEFAULT 0,
    ADD COLUMN bloqueado_hasta   TIMESTAMPTZ,
    ADD COLUMN ultimo_acceso     TIMESTAMPTZ;

ALTER TABLE usuario ADD CONSTRAINT chk_usuario_intentos_fallidos CHECK (intentos_fallidos >= 0);

-- 2) Nueva accion de bitacora
ALTER TABLE bitacora DROP CONSTRAINT ck_bitacora_accion;
ALTER TABLE bitacora ADD CONSTRAINT ck_bitacora_accion
    CHECK (accion IN ('INSERT', 'UPDATE', 'DELETE', 'ALERTA', 'SEGURIDAD'));

-- 3) Trigger de usuario: altas y bajas como siempre; los cambios solo si
--    cambio algo mas que el control de acceso.
DROP TRIGGER IF EXISTS trg_bitacora_usuario ON usuario;

CREATE TRIGGER trg_bitacora_usuario
    AFTER INSERT OR DELETE ON usuario
    FOR EACH ROW EXECUTE FUNCTION registrar_bitacora(
        'id_usuario', 'password', 'intentos_fallidos', 'bloqueado_hasta', 'ultimo_acceso');

CREATE TRIGGER trg_bitacora_usuario_cambio
    AFTER UPDATE ON usuario
    FOR EACH ROW
    WHEN ((to_jsonb(OLD) - ARRAY['intentos_fallidos', 'bloqueado_hasta', 'ultimo_acceso'])
          IS DISTINCT FROM
          (to_jsonb(NEW) - ARRAY['intentos_fallidos', 'bloqueado_hasta', 'ultimo_acceso']))
    EXECUTE FUNCTION registrar_bitacora(
        'id_usuario', 'password', 'intentos_fallidos', 'bloqueado_hasta', 'ultimo_acceso');
