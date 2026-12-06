-- =====================================================================
-- CRECONF - V29__autor_en_bitacora_y_usuario_de_la_app.sql
--
-- 1. AUTOR EN LA BITACORA. La aplicacion marca cada conexion con quien
--    esta conectado (set_config('app.id_usuario', ...), ver
--    UsuarioEnLaBase). Los triggers de la bitacora (pedido, cliente,
--    insumo, usuario, pago) ahora guardan ese autor en bitacora.id_usuario.
--    Sin sesion (arranque, migraciones, pruebas) queda NULL, como antes.
--
-- 2. USUARIO DE BASE PARA LA APP (preparado, se activa cuando exista).
--    Hoy la app entra con el dueño de las tablas: puede desactivar
--    triggers y se salta el Row Level Security. Para una empresa, la app
--    debe entrar con un rol limitado (creconf_app) y las migraciones con el
--    dueño. otorgar_permisos_app() le da a creconf_app justo lo necesario:
--    leer y escribir datos, SOLO agregar a la bitacora, y una politica de
--    RLS por tabla. Si el rol no existe no hace nada (local y pruebas).
--    Se llama aqui y en afterMigrate.sql (cada arranque), asi las tablas
--    nuevas quedan cubiertas solas. Pasos en docs/DESPLIEGUE.md.
-- =====================================================================

SET LOCAL lock_timeout = '30s';

-- ---------------------------------------------------------------- 1. autor
CREATE OR REPLACE FUNCTION autor_actual()
RETURNS INT AS $$
    SELECT NULLIF(current_setting('app.id_usuario', true), '')::INT;
$$ LANGUAGE sql STABLE;

CREATE OR REPLACE FUNCTION registrar_bitacora()
RETURNS TRIGGER AS $$
DECLARE
    v_pk_column   TEXT := TG_ARGV[0];
    v_excluir     TEXT[] := COALESCE(TG_ARGV[1:TG_NARGS - 1], ARRAY[]::TEXT[]);
    v_nuevo       JSONB;
    v_anterior    JSONB;
BEGIN
    IF TG_OP IN ('INSERT', 'UPDATE') THEN
        v_nuevo := to_jsonb(NEW) - v_excluir;
    END IF;
    IF TG_OP IN ('UPDATE', 'DELETE') THEN
        v_anterior := to_jsonb(OLD) - v_excluir;
    END IF;

    INSERT INTO bitacora (id_usuario, tabla_afectada, registro_afectado, accion, datos_anteriores, datos_nuevos)
    VALUES (autor_actual(), TG_TABLE_NAME,
            (COALESCE(v_nuevo, v_anterior) ->> v_pk_column)::INT,
            TG_OP, v_anterior, v_nuevo);

    RETURN CASE WHEN TG_OP = 'DELETE' THEN OLD ELSE NEW END;
END;
$$ LANGUAGE plpgsql;

CREATE OR REPLACE FUNCTION bitacora_pago()
RETURNS TRIGGER AS $$
BEGIN
    INSERT INTO bitacora (id_usuario, tabla_afectada, registro_afectado, accion, datos_anteriores, datos_nuevos)
    VALUES (COALESCE(autor_actual(),
                     CASE WHEN TG_OP = 'INSERT' THEN NEW.id_usuario_registro
                          ELSE COALESCE(NEW.id_usuario_verificacion, NEW.id_usuario_registro) END),
            'pago', NEW.id_pago, TG_OP,
            CASE WHEN TG_OP = 'UPDATE' THEN to_jsonb(OLD) END,
            to_jsonb(NEW));
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

-- ---------------------------------------------------------------- 2. usuario de la app
CREATE OR REPLACE FUNCTION otorgar_permisos_app()
RETURNS VOID AS $$
DECLARE
    t RECORD;
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'creconf_app') THEN
        RETURN;
    END IF;

    GRANT USAGE ON SCHEMA public TO creconf_app;
    GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA public TO creconf_app;
    GRANT USAGE, SELECT, UPDATE ON ALL SEQUENCES IN SCHEMA public TO creconf_app;
    GRANT EXECUTE ON ALL FUNCTIONS IN SCHEMA public TO creconf_app;
    -- la bitacora solo se agrega; el historial de migraciones no es de la app
    REVOKE UPDATE, DELETE, TRUNCATE ON bitacora FROM creconf_app;
    REVOKE ALL ON flyway_schema_history FROM creconf_app;

    -- Row Level Security (V27): una politica por tabla para creconf_app
    FOR t IN SELECT tablename FROM pg_tables
             WHERE schemaname = 'public' AND tablename <> 'flyway_schema_history' LOOP
        IF NOT EXISTS (SELECT 1 FROM pg_policies
                       WHERE schemaname = 'public' AND tablename = t.tablename AND policyname = 'app_lee') THEN
            EXECUTE format('CREATE POLICY app_lee ON public.%I FOR SELECT TO creconf_app USING (true)', t.tablename);
            EXECUTE format('CREATE POLICY app_agrega ON public.%I FOR INSERT TO creconf_app WITH CHECK (true)', t.tablename);
            IF t.tablename <> 'bitacora' THEN
                EXECUTE format('CREATE POLICY app_cambia ON public.%I FOR UPDATE TO creconf_app USING (true) WITH CHECK (true)', t.tablename);
                EXECUTE format('CREATE POLICY app_borra ON public.%I FOR DELETE TO creconf_app USING (true)', t.tablename);
            END IF;
        END IF;
    END LOOP;
END;
$$ LANGUAGE plpgsql;

SELECT otorgar_permisos_app();
