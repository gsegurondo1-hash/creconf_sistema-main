-- =====================================================================
-- CRECONF - V17__clientes_cumpleanos_y_registro.sql
-- =====================================================================
-- Observaciones de la empresa sobre Clientes (Fase 3.1):
--
--  1. fecha_nacimiento: cumpleaños del cliente (opcional). Sirve para el
--     recordatorio de cumpleaños del dia y la lista del mes.
--  2. fecha_registro ("Cliente desde"): fecha y hora en que el cliente
--     entro al sistema. La pone la base al crear el cliente.
--  3. registrado_por: usuario que lo registro. Lo pone la aplicacion al
--     crear el cliente (desde la sesion, nunca de un campo escrito).
--
-- Clientes que ya existen: "Cliente desde" se recupera de la bitacora
-- (el INSERT que dejo el trigger trg_bitacora_cliente). Si no hay
-- bitacora, se usa su primer pedido y, si tampoco, el momento de esta
-- migracion. La bitacora no guardaba quien hizo el INSERT, asi que en
-- esos clientes registrado_por queda vacio ("sin dato").
--
-- Ambas columnas son de solo lectura: un trigger las conserva aunque
-- alguien intente cambiarlas.
-- =====================================================================

ALTER TABLE cliente
    ADD COLUMN fecha_nacimiento DATE,
    ADD COLUMN fecha_registro   TIMESTAMPTZ,
    ADD COLUMN registrado_por   INT REFERENCES usuario (id_usuario);

ALTER TABLE cliente ADD CONSTRAINT chk_cliente_fecha_nacimiento
    CHECK (fecha_nacimiento IS NULL OR fecha_nacimiento >= DATE '1900-01-01');

-- "Cliente desde" de los clientes que ya existen
UPDATE cliente c
SET fecha_registro = COALESCE(
        (SELECT min(b.fecha_evento) FROM bitacora b
          WHERE b.tabla_afectada = 'cliente' AND b.accion = 'INSERT' AND b.registro_afectado = c.id_cliente),
        (SELECT min(p.fecha_ingreso) FROM pedido p WHERE p.id_cliente = c.id_cliente),
        now()),
    registrado_por = (SELECT b.id_usuario FROM bitacora b
                       WHERE b.tabla_afectada = 'cliente' AND b.accion = 'INSERT' AND b.registro_afectado = c.id_cliente
                         AND b.id_usuario IS NOT NULL
                       ORDER BY b.fecha_evento LIMIT 1);

ALTER TABLE cliente
    ALTER COLUMN fecha_registro SET DEFAULT now(),
    ALTER COLUMN fecha_registro SET NOT NULL;

-- Solo lectura: "Cliente desde" y "Registrado por" no se cambian despues del alta
CREATE OR REPLACE FUNCTION conservar_registro_cliente()
RETURNS TRIGGER AS $$
BEGIN
    NEW.fecha_registro := OLD.fecha_registro;
    NEW.registrado_por := OLD.registrado_por;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_conservar_registro_cliente
    BEFORE UPDATE ON cliente
    FOR EACH ROW EXECUTE FUNCTION conservar_registro_cliente();

-- Cumpleaños del dia / del mes
CREATE INDEX idx_cliente_cumpleanos
    ON cliente ((extract(month FROM fecha_nacimiento)), (extract(day FROM fecha_nacimiento)))
    WHERE fecha_nacimiento IS NOT NULL;
