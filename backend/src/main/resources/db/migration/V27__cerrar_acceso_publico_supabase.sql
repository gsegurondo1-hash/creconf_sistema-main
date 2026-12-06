-- =====================================================================
-- CRECONF - V27__cerrar_acceso_publico_supabase.sql  (seguridad)
--
-- Defensa en profundidad para la base en Supabase. Supabase trae una
-- "Data API" que publica por internet todo el esquema public para los
-- roles anon / authenticated. La app NO la usa (entra por JDBC como
-- dueña de las tablas) y debe estar apagada; pero si alguien la
-- encendiera por error, hoy cualquiera con la clave publica podria leer
-- clientes, pagos y usuarios. Con esta migracion eso ya no es posible:
--
--  1. Row Level Security en TODAS las tablas de public, sin politicas:
--     nadie que no sea el dueño ve ni toca una fila. El dueño (el usuario
--     con que se conecta la app y corre Flyway) no se ve afectado.
--  2. Se quitan los permisos de anon, authenticated y service_role sobre
--     tablas, vistas, secuencias y funciones de public, y tambien los
--     permisos por defecto para lo que se cree despues.
--
-- En un Postgres comun (local, pruebas) esos roles no existen: el paso 2
-- se salta solo. Regla desde ahora: toda tabla nueva lleva
-- "ALTER TABLE x ENABLE ROW LEVEL SECURITY" (lo vigila SeguridadBaseIT).
-- =====================================================================

-- Si otra conexion tiene tomada una tabla, no esperar para siempre: fallar a los 30 s (Flyway deshace
-- la migracion entera y la app anterior sigue funcionando).
SET LOCAL lock_timeout = '30s';

DO $$
DECLARE
    t RECORD;
BEGIN
    -- flyway_schema_history queda fuera: Flyway la tiene abierta mientras migra (modificarla aqui se
    -- bloquearia a si misma) y solo guarda el historial de migraciones; el paso 2 le quita los permisos.
    FOR t IN SELECT tablename FROM pg_tables
             WHERE schemaname = 'public' AND tablename <> 'flyway_schema_history' LOOP
        EXECUTE format('ALTER TABLE public.%I ENABLE ROW LEVEL SECURITY', t.tablename);
    END LOOP;
END $$;

DO $$
DECLARE
    r TEXT;
BEGIN
    FOREACH r IN ARRAY ARRAY['anon', 'authenticated', 'service_role'] LOOP
        IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = r) THEN
            EXECUTE format('REVOKE ALL ON ALL TABLES IN SCHEMA public FROM %I', r);
            EXECUTE format('REVOKE ALL ON ALL SEQUENCES IN SCHEMA public FROM %I', r);
            EXECUTE format('REVOKE ALL ON ALL FUNCTIONS IN SCHEMA public FROM %I', r);
            EXECUTE format('ALTER DEFAULT PRIVILEGES IN SCHEMA public REVOKE ALL ON TABLES FROM %I', r);
            EXECUTE format('ALTER DEFAULT PRIVILEGES IN SCHEMA public REVOKE ALL ON SEQUENCES FROM %I', r);
            EXECUTE format('ALTER DEFAULT PRIVILEGES IN SCHEMA public REVOKE ALL ON FUNCTIONS FROM %I', r);
        END IF;
    END LOOP;
END $$;
