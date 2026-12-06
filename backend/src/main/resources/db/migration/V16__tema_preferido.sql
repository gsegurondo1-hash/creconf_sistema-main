-- =====================================================================
-- CRECONF - V16__tema_preferido.sql
-- =====================================================================
-- Tema visual (claro u oscuro) que eligio cada usuario. Se guarda en la
-- base para que lo encuentre igual desde cualquier equipo; se aplica al
-- iniciar sesion.
--
-- Cambiar el tema es una preferencia, no un dato del negocio: el trigger
-- de bitacora de usuario lo ignora igual que ignora los datos de acceso
-- (V14). Cualquier otro cambio del usuario se sigue registrando.
-- =====================================================================

ALTER TABLE usuario
    ADD COLUMN tema_preferido VARCHAR(10) NOT NULL DEFAULT 'claro';

ALTER TABLE usuario ADD CONSTRAINT chk_usuario_tema_preferido
    CHECK (tema_preferido IN ('claro', 'oscuro'));

DROP TRIGGER IF EXISTS trg_bitacora_usuario ON usuario;
DROP TRIGGER IF EXISTS trg_bitacora_usuario_cambio ON usuario;

CREATE TRIGGER trg_bitacora_usuario
    AFTER INSERT OR DELETE ON usuario
    FOR EACH ROW EXECUTE FUNCTION registrar_bitacora(
        'id_usuario', 'password', 'intentos_fallidos', 'bloqueado_hasta', 'ultimo_acceso', 'tema_preferido');

CREATE TRIGGER trg_bitacora_usuario_cambio
    AFTER UPDATE ON usuario
    FOR EACH ROW
    WHEN ((to_jsonb(OLD) - ARRAY['intentos_fallidos', 'bloqueado_hasta', 'ultimo_acceso', 'tema_preferido'])
          IS DISTINCT FROM
          (to_jsonb(NEW) - ARRAY['intentos_fallidos', 'bloqueado_hasta', 'ultimo_acceso', 'tema_preferido']))
    EXECUTE FUNCTION registrar_bitacora(
        'id_usuario', 'password', 'intentos_fallidos', 'bloqueado_hasta', 'ultimo_acceso', 'tema_preferido');
