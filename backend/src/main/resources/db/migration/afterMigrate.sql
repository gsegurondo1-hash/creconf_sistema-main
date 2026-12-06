-- Flyway lo corre despues de cada migracion (en cada arranque). Da al usuario limitado de la app
-- (creconf_app, si existe) los permisos y politicas de las tablas nuevas. Ver V29.
-- Solo si la funcion ya existe (si se migra hasta una version anterior a V29, no hace nada).
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_proc WHERE proname = 'otorgar_permisos_app') THEN
        PERFORM otorgar_permisos_app();
    END IF;
END $$;
