-- =====================================================================
-- CRECONF - V11__cuentas_por_area.sql
-- =====================================================================
-- El sistema pasa a tener exactamente 5 cuentas, una por area:
--   admin@creconf.com       Administrador  Gerencia
--   ventas@creconf.com      Asesor         Ventas
--   diseno@creconf.com      Diseñador      Diseño
--   produccion@creconf.com  Producción     Producción
--   almacen@creconf.com     Almacén        Almacén
-- Los clientes ya NO inician sesion: cliente.id_usuario pasa a ser opcional.
-- El rol "Cliente" se conserva (sin usuarios) para un posible portal futuro.
--
--  1. cliente.id_usuario deja de ser obligatorio.
--  2. Las cuentas demo roger/luis/marco/patricia se RENOMBRAN (no se borran)
--     para no romper los pedidos, disenos, etapas y despachos que las
--     referencian. Si V5 (datos demo) no se aplico, la cuenta se crea.
--  3. junior, andres, douglas y los usuarios de los clientes demo se borran
--     si nada los referencia; si algo los referencia, se deshabilitan.
--  4. Cada cuenta recibe una contraseña inicial distinta (BCrypt costo 10).
--     La bitacora de usuario no guarda password (V9).
--  5. Verificacion final: si no quedan 5 cuentas habilitadas, una por
--     area, la migracion falla y no se aplica nada.
-- =====================================================================

-- ---------------------------------------------------------------------
-- 1) El cliente ya no necesita usuario
-- ---------------------------------------------------------------------
ALTER TABLE cliente ALTER COLUMN id_usuario DROP NOT NULL;

-- ---------------------------------------------------------------------
-- 2) Cuentas por area: renombrar la demo o crearla si no existe
-- ---------------------------------------------------------------------
DO $$
DECLARE
    v_cuenta     RECORD;
    v_id_usuario INT;
BEGIN
    FOR v_cuenta IN
        SELECT * FROM (VALUES
            ('roger@creconf.com',    'ventas@creconf.com',     'Ventas CRECONF',     'Asesor',     'Ventas'),
            ('luis@creconf.com',     'diseno@creconf.com',     'Diseño CRECONF',     'Diseñador',  'Diseño'),
            ('marco@creconf.com',    'produccion@creconf.com', 'Producción CRECONF', 'Producción', 'Producción'),
            ('patricia@creconf.com', 'almacen@creconf.com',    'Almacén CRECONF',    'Almacén',    'Almacén')
        ) AS c(email_demo, email, nombre, rol, area)
    LOOP
        UPDATE usuario
        SET email = v_cuenta.email, nombre = v_cuenta.nombre, habilitado = TRUE
        WHERE email = v_cuenta.email_demo
        RETURNING id_usuario INTO v_id_usuario;

        IF v_id_usuario IS NULL THEN
            SELECT id_usuario INTO v_id_usuario FROM usuario WHERE email = v_cuenta.email;
        END IF;

        IF v_id_usuario IS NULL THEN
            -- Sin datos demo (V5 omitida): se crea la cuenta.
            -- La contraseña definitiva se asigna en el paso 4.
            INSERT INTO usuario (id_rol, nombre, email, password)
            VALUES ((SELECT id_rol FROM rol WHERE nombre = v_cuenta.rol),
                    v_cuenta.nombre, v_cuenta.email, crypt(gen_random_uuid()::TEXT, gen_salt('bf', 10)))
            RETURNING id_usuario INTO v_id_usuario;
        END IF;

        INSERT INTO empleado (id_usuario, tipo_contrato, area_responsable)
        VALUES (v_id_usuario, 'Indefinido', v_cuenta.area)
        ON CONFLICT (id_usuario) DO UPDATE
            SET area_responsable = EXCLUDED.area_responsable, habilitado = TRUE;
    END LOOP;
END $$;

-- ---------------------------------------------------------------------
-- 3) Retirar las demas cuentas demo
-- ---------------------------------------------------------------------
-- Primero se desvinculan los clientes: cliente.id_usuario tiene
-- ON DELETE CASCADE y borrar el usuario borraria tambien al cliente.
UPDATE cliente SET id_usuario = NULL
WHERE id_usuario IN (SELECT id_usuario FROM usuario
                     WHERE email IN ('carlos.medina@gmail.com', 'club.oriente@gmail.com'));

DO $$
DECLARE
    v_usuario     RECORD;
    v_referencias BIGINT;
BEGIN
    FOR v_usuario IN
        SELECT u.id_usuario, u.email, e.id_empleado
        FROM usuario u
        LEFT JOIN empleado e ON e.id_usuario = u.id_usuario
        WHERE u.email IN ('junior@creconf.com', 'andres@creconf.com', 'douglas@creconf.com',
                          'carlos.medina@gmail.com', 'club.oriente@gmail.com')
    LOOP
        -- Todo lo que apunta al usuario o a su fila de empleado
        -- (pago no referencia usuarios, por eso no aparece).
        SELECT (SELECT COUNT(*) FROM cliente                WHERE id_usuario              = v_usuario.id_usuario)
             + (SELECT COUNT(*) FROM compra                 WHERE registrado_por          = v_usuario.id_usuario)
             + (SELECT COUNT(*) FROM movimiento_inventario  WHERE id_usuario_solicitante  = v_usuario.id_usuario)
             + (SELECT COUNT(*) FROM despacho_agenda        WHERE id_usuario_registra     = v_usuario.id_usuario)
             + (SELECT COUNT(*) FROM bitacora               WHERE id_usuario              = v_usuario.id_usuario)
             + (SELECT COUNT(*) FROM cotizacion             WHERE id_asesor               = v_usuario.id_empleado)
             + (SELECT COUNT(*) FROM pedido                 WHERE id_asesor               = v_usuario.id_empleado)
             + (SELECT COUNT(*) FROM diseno                 WHERE id_disenador            = v_usuario.id_empleado)
             + (SELECT COUNT(*) FROM seguimiento_produccion WHERE id_empleado_responsable = v_usuario.id_empleado)
             + (SELECT COUNT(*) FROM reposicion             WHERE id_empleado_reporta     = v_usuario.id_empleado)
        INTO v_referencias;

        IF v_referencias = 0 THEN
            DELETE FROM empleado WHERE id_usuario = v_usuario.id_usuario;
            DELETE FROM usuario  WHERE id_usuario = v_usuario.id_usuario;
            RAISE NOTICE 'V11: usuario % borrado', v_usuario.email;
        ELSE
            UPDATE empleado SET habilitado = FALSE WHERE id_usuario = v_usuario.id_usuario;
            UPDATE usuario  SET habilitado = FALSE WHERE id_usuario = v_usuario.id_usuario;
            RAISE WARNING 'V11: usuario % tiene % referencia(s); se DESHABILITA en vez de borrarlo',
                v_usuario.email, v_referencias;
        END IF;
    END LOOP;
END $$;

-- ---------------------------------------------------------------------
-- 4) Contraseñas iniciales, una distinta por cuenta
-- ---------------------------------------------------------------------
UPDATE usuario SET password = crypt('Admin#Creconf26',   gen_salt('bf', 10)) WHERE email = 'admin@creconf.com';
UPDATE usuario SET password = crypt('Ventas#Creconf26',  gen_salt('bf', 10)) WHERE email = 'ventas@creconf.com';
UPDATE usuario SET password = crypt('Diseno#Creconf26',  gen_salt('bf', 10)) WHERE email = 'diseno@creconf.com';
UPDATE usuario SET password = crypt('Produc#Creconf26',  gen_salt('bf', 10)) WHERE email = 'produccion@creconf.com';
UPDATE usuario SET password = crypt('Almacen#Creconf26', gen_salt('bf', 10)) WHERE email = 'almacen@creconf.com';

-- ---------------------------------------------------------------------
-- 5) Verificacion: 5 cuentas habilitadas, una por area
-- ---------------------------------------------------------------------
DO $$
DECLARE
    v_habilitados INT;
    v_correctas   INT;
BEGIN
    SELECT COUNT(*) INTO v_habilitados FROM usuario WHERE habilitado;

    SELECT COUNT(*) INTO v_correctas
    FROM usuario u
    JOIN rol r      ON r.id_rol = u.id_rol
    JOIN empleado e ON e.id_usuario = u.id_usuario
    WHERE u.habilitado AND e.habilitado
      AND (u.email, r.nombre, e.area_responsable) IN (
            ('admin@creconf.com',      'Administrador', 'Gerencia'),
            ('ventas@creconf.com',     'Asesor',        'Ventas'),
            ('diseno@creconf.com',     'Diseñador',     'Diseño'),
            ('produccion@creconf.com', 'Producción',    'Producción'),
            ('almacen@creconf.com',    'Almacén',       'Almacén'));

    IF v_habilitados <> 5 OR v_correctas <> 5 THEN
        RAISE EXCEPTION 'V11: se esperaban 5 cuentas habilitadas (una por area); hay % habilitadas y % correctas',
            v_habilitados, v_correctas;
    END IF;
END $$;
