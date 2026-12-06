-- =====================================================================
-- CRECONF - V7__ajuste_validacion_fecha_entrega.sql
--
-- Bug: trg_validar_fecha_entrega se dispara con "UPDATE OF
-- fecha_entrega_estimada", y eso ocurre cada vez que la columna aparece
-- en el SET, AUNQUE su valor no cambie. En un pedido atrasado (fecha ya
-- vencida) cualquier UPDATE que incluyera la columna fallaba con "La
-- fecha de entrega estimada no puede ser anterior a hoy": el pedido
-- quedaba congelado, sin poder cambiar ni su estado.
--
-- AHORA: en INSERT se valida siempre; en UPDATE solo si la fecha
-- realmente cambia. (El backend ademas usa @DynamicUpdate en Pedido,
-- asi que solo manda las columnas modificadas.)
-- =====================================================================

CREATE OR REPLACE FUNCTION validar_fecha_entrega()
RETURNS TRIGGER AS $$
BEGIN
    IF TG_OP = 'UPDATE' AND NEW.fecha_entrega_estimada IS NOT DISTINCT FROM OLD.fecha_entrega_estimada THEN
        RETURN NEW;
    END IF;

    IF NEW.fecha_entrega_estimada < CURRENT_DATE THEN
        RAISE EXCEPTION 'La fecha de entrega estimada (%) no puede ser anterior a hoy',
            NEW.fecha_entrega_estimada;
    END IF;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;
