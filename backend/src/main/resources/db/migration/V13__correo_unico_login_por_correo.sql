-- =====================================================================
-- CRECONF - V13__correo_unico_login_por_correo.sql
-- =====================================================================
-- El login vuelve a ser con CORREO + contraseña. Cada correo es unico y
-- define el rol con el que se entra.
--
--  1. Revisa que no haya correos repetidos ignorando mayusculas y
--     espacios. Si los hay, la migracion se detiene y dice cuales.
--  2. Normaliza los correos existentes (sin espacios, en minusculas).
--  3. Indice unico sobre lower(email) y CHECK de que el correo se guarde
--     ya normalizado (Ventas@x.com y ventas@x.com chocan).
--  4. Avisos (no detienen la migracion): cuentas con rol Cliente (no
--     pueden iniciar sesion) y empleados cuya area no coincide con el
--     mapeo fijo rol -> area.
--
-- La columna username NO se borra, pero ya no se usa para entrar.
-- =====================================================================

-- 1) Duplicados ignorando mayusculas/espacios
DO $$
DECLARE
    v_duplicados TEXT;
BEGIN
    SELECT string_agg(correo || ' (' || cuantos || ' usuarios)', ', ')
    INTO v_duplicados
    FROM (SELECT lower(btrim(email)) AS correo, COUNT(*) AS cuantos
          FROM usuario
          GROUP BY lower(btrim(email))
          HAVING COUNT(*) > 1) d;

    IF v_duplicados IS NOT NULL THEN
        RAISE EXCEPTION 'V13: hay correos repetidos (sin distinguir mayusculas): %. Corrigelos y vuelve a arrancar.',
            v_duplicados;
    END IF;
END $$;

-- 2) Normalizar los existentes
UPDATE usuario SET email = lower(btrim(email)) WHERE email <> lower(btrim(email));

-- 3) Unico sin distinguir mayusculas, y siempre guardado normalizado
CREATE UNIQUE INDEX ux_usuario_email_lower ON usuario (lower(email));
ALTER TABLE usuario ADD CONSTRAINT chk_usuario_email_normalizado
    CHECK (email = lower(btrim(email)));

-- 4) Avisos
DO $$
DECLARE
    v_fila RECORD;
BEGIN
    FOR v_fila IN
        SELECT u.email FROM usuario u JOIN rol r ON r.id_rol = u.id_rol
        WHERE r.nombre = 'Cliente' AND u.habilitado
    LOOP
        RAISE WARNING 'V13: % tiene rol Cliente y habilitado; los clientes no pueden iniciar sesion', v_fila.email;
    END LOOP;

    FOR v_fila IN
        SELECT u.email, r.nombre AS rol, e.area_responsable
        FROM usuario u
        JOIN rol r ON r.id_rol = u.id_rol
        JOIN empleado e ON e.id_usuario = u.id_usuario
        WHERE u.habilitado AND e.habilitado
          AND (r.nombre, e.area_responsable) NOT IN (
                ('Administrador', 'Gerencia'), ('Asesor', 'Ventas'), ('Diseñador', 'Diseño'),
                ('Producción', 'Producción'), ('Almacén', 'Almacén'))
    LOOP
        RAISE WARNING 'V13: % tiene rol % pero area %, que no coincide con el mapeo rol -> area',
            v_fila.email, v_fila.rol, v_fila.area_responsable;
    END LOOP;
END $$;
