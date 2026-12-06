-- =====================================================================
-- CRECONF - V8__flujo_diseno_y_produccion.sql
--
-- Corrige el flujo de diseño y produccion (bugs encontrados al construir
-- el Ciclo 3):
--
--  1. Al aprobar el diseño, el pedido saltaba directo a 'En Producción',
--     sin pasar por 'Diseño Aprobado' ni 'Coordinando Lista' y sin
--     exigir el anticipo. AHORA pasa a 'Diseño Aprobado'.
--
--  2. Si el cliente RECHAZABA el diseño, se CANCELABA el pedido entero.
--     AHORA el rechazo solo devuelve el diseño a correccion: suma una
--     revision y guarda la observacion del cliente; el pedido sigue vivo.
--
--  3. Un pedido quedaba 'Listo para Despacho' con UNA sola etapa
--     completada (se contaban etapas pendientes solo entre las que ya
--     existian). AHORA exige las 5 etapas completadas.
--
--  4. Cada etapa completada volvia a poner el pedido 'En Producción'
--     sin mirar su estado (podia "revivir" un pedido cancelado).
--     AHORA solo avanza pedidos que estan 'En Producción'.
--
--  5. Al terminar se creaba solo un "sobrante" del 5% en stock_producto,
--     una cantidad que nadie conto. Se elimina: los sobrantes reales se
--     registraran con su cantidad en el modulo de inventario (Ciclo 4).
-- =====================================================================

-- ---------------------------------------------------------------------
-- Diseño: revisiones y observaciones del cliente
-- ---------------------------------------------------------------------
ALTER TABLE diseno
    ADD COLUMN revisiones INT NOT NULL DEFAULT 0 CHECK (revisiones >= 0),
    ADD COLUMN observaciones_cliente TEXT;

CREATE OR REPLACE FUNCTION actualizar_estado_diseno()
RETURNS TRIGGER AS $$
BEGIN
    IF OLD.estado_diseno = 'Aprobado' AND NEW.estado_diseno <> 'Aprobado' THEN
        RAISE EXCEPTION 'El diseño % ya fue aprobado y no puede cambiar de estado', NEW.nro_diseno;
    END IF;

    IF NEW.estado_diseno = 'En Proceso' AND OLD.estado_diseno <> 'En Proceso' THEN
        NEW.fecha_trabajo := COALESCE(NEW.fecha_trabajo, CURRENT_TIMESTAMP);

    ELSIF NEW.estado_diseno = 'Aprobado' AND OLD.estado_diseno <> 'Aprobado' THEN
        NEW.fecha_aprobacion := CURRENT_TIMESTAMP;
        NEW.tiempo_respuesta_horas := ROUND((EXTRACT(EPOCH FROM (CURRENT_TIMESTAMP - NEW.fecha_asignacion)) / 3600)::NUMERIC, 2);

        UPDATE pedido
        SET estado_pedido = 'Diseño Aprobado'
        WHERE id_pedido = NEW.id_pedido
          AND estado_pedido = 'Coordinando Diseño';

    ELSIF NEW.estado_diseno = 'Rechazado' AND OLD.estado_diseno <> 'Rechazado' THEN
        NEW.revisiones := OLD.revisiones + 1;
    END IF;

    RETURN NEW;
END;
$$ LANGUAGE plpgsql;
-- (trg_actualizar_estado_diseno ya apunta a esta funcion)

-- ---------------------------------------------------------------------
-- Produccion: avance del pedido solo con las 5 etapas completadas
-- ---------------------------------------------------------------------
DROP TRIGGER IF EXISTS trg_generar_stock_excedente ON seguimiento_produccion;
DROP FUNCTION IF EXISTS generar_stock_excedente();

CREATE OR REPLACE FUNCTION actualizar_estado_pedido_produccion(p_id_pedido INT)
RETURNS VOID AS $$
DECLARE
    v_total_etapas      INT := array_length(enum_range(NULL::etapa_produccion_enum), 1);
    v_etapas_completas  INT;
    v_diseno_aprobado   BOOLEAN;
BEGIN
    SELECT COUNT(DISTINCT etapa_produccion) INTO v_etapas_completas
    FROM seguimiento_produccion
    WHERE id_pedido = p_id_pedido AND estado_etapa = 'Completado';

    SELECT EXISTS (
        SELECT 1 FROM diseno WHERE id_pedido = p_id_pedido AND estado_diseno = 'Aprobado'
    ) INTO v_diseno_aprobado;

    IF v_etapas_completas = v_total_etapas AND v_diseno_aprobado THEN
        UPDATE pedido
        SET estado_pedido = 'Listo para Despacho'
        WHERE id_pedido = p_id_pedido
          AND estado_pedido = 'En Producción';
    END IF;
END;
$$ LANGUAGE plpgsql;

CREATE OR REPLACE FUNCTION avance_produccion()
RETURNS TRIGGER AS $$
BEGIN
    IF NEW.estado_etapa = 'Completado' AND OLD.estado_etapa <> 'Completado' THEN
        PERFORM actualizar_estado_pedido_produccion(NEW.id_pedido);
    END IF;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

-- AFTER: la fila ya esta guardada cuando se cuentan las etapas completas
CREATE TRIGGER trg_avance_produccion
    AFTER UPDATE OF estado_etapa ON seguimiento_produccion
    FOR EACH ROW
    EXECUTE FUNCTION avance_produccion();

-- Una misma etapa no puede estar abierta dos veces a la vez en un pedido
CREATE UNIQUE INDEX IF NOT EXISTS ux_seguimiento_etapa_abierta
    ON seguimiento_produccion (id_pedido, etapa_produccion)
    WHERE estado_etapa = 'En Proceso';

-- Tablero de produccion: etapas abiertas por pedido
CREATE INDEX IF NOT EXISTS idx_seguimiento_abiertas
    ON seguimiento_produccion (id_pedido)
    WHERE estado_etapa = 'En Proceso';
