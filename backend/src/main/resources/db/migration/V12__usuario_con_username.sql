-- =====================================================================
-- CRECONF - V12__usuario_con_username.sql
-- =====================================================================
-- El login pasa a ser con un nombre de USUARIO corto (no el correo), sin
-- distinguir mayusculas: "Admin" y "admin" son la misma cuenta.
--
--  1. Nueva columna usuario.username.
--  2. Las 5 cuentas por area (V11) reciben username, nombre corto y
--     contraseña nueva (BCrypt costo 10).
--  3. Cualquier otro usuario (solo pueden quedar deshabilitados) recibe
--     como username la parte de su correo antes de la @ (limpia).
--  4. username pasa a NOT NULL, con formato valido y unico sin
--     distinguir mayusculas (indice unico sobre lower(username)).
--  5. Verificacion final: las 5 cuentas quedan como se espera.
-- =====================================================================

-- 1) Columna nueva (se llena antes de volverla obligatoria)
ALTER TABLE usuario ADD COLUMN username VARCHAR(30);

-- 2) Las 5 cuentas por area
UPDATE usuario SET username = 'admin',      nombre = 'Admin',
                   password = crypt('Admin123',      gen_salt('bf', 10)) WHERE email = 'admin@creconf.com';
UPDATE usuario SET username = 'ventas',     nombre = 'Ventas',
                   password = crypt('Ventas123',     gen_salt('bf', 10)) WHERE email = 'ventas@creconf.com';
UPDATE usuario SET username = 'diseno',     nombre = 'Diseño',
                   password = crypt('Diseno123',     gen_salt('bf', 10)) WHERE email = 'diseno@creconf.com';
UPDATE usuario SET username = 'produccion', nombre = 'Producción',
                   password = crypt('Produccion123', gen_salt('bf', 10)) WHERE email = 'produccion@creconf.com';
UPDATE usuario SET username = 'almacen',    nombre = 'Almacén',
                   password = crypt('Almacen123',    gen_salt('bf', 10)) WHERE email = 'almacen@creconf.com';

-- 3) Los demas: parte del correo antes de la @, solo con caracteres
--    validos. Si queda muy corta o ya esta tomada, se le agrega el id.
DO $$
DECLARE
    v_usuario RECORD;
    v_base    VARCHAR;
BEGIN
    FOR v_usuario IN SELECT id_usuario, email FROM usuario WHERE username IS NULL ORDER BY id_usuario LOOP
        v_base := LEFT(regexp_replace(lower(split_part(v_usuario.email, '@', 1)), '[^a-z0-9._-]', '', 'g'), 30);

        IF length(v_base) < 3
           OR EXISTS (SELECT 1 FROM usuario WHERE lower(username) = v_base) THEN
            v_base := LEFT(v_base, 20) || '_' || v_usuario.id_usuario;
        END IF;

        UPDATE usuario SET username = v_base WHERE id_usuario = v_usuario.id_usuario;
        RAISE NOTICE 'V12: % queda con username %', v_usuario.email, v_base;
    END LOOP;
END $$;

-- 4) Obligatorio, con formato y unico sin distinguir mayusculas
ALTER TABLE usuario ALTER COLUMN username SET NOT NULL;
ALTER TABLE usuario ADD CONSTRAINT chk_usuario_username
    CHECK (username ~ '^[A-Za-z0-9._-]{3,30}$');
CREATE UNIQUE INDEX ux_usuario_username_lower ON usuario (lower(username));

-- 5) Verificacion
DO $$
DECLARE
    v_correctas INT;
BEGIN
    SELECT COUNT(*) INTO v_correctas
    FROM usuario u
    JOIN rol r      ON r.id_rol = u.id_rol
    JOIN empleado e ON e.id_usuario = u.id_usuario
    WHERE u.habilitado AND e.habilitado
      AND (u.username, u.nombre, r.nombre, e.area_responsable) IN (
            ('admin',      'Admin',      'Administrador', 'Gerencia'),
            ('ventas',     'Ventas',     'Asesor',        'Ventas'),
            ('diseno',     'Diseño',     'Diseñador',     'Diseño'),
            ('produccion', 'Producción', 'Producción',    'Producción'),
            ('almacen',    'Almacén',    'Almacén',       'Almacén'));

    IF v_correctas <> 5 OR (SELECT COUNT(*) FROM usuario WHERE habilitado) <> 5 THEN
        RAISE EXCEPTION 'V12: las 5 cuentas por area no quedaron como se esperaba (% correctas)', v_correctas;
    END IF;
END $$;
