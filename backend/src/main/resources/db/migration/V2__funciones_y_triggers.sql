-- =====================================================================
-- CRECONF - V2__funciones_y_triggers.sql
-- =====================================================================

CREATE OR REPLACE FUNCTION registrar_bitacora()
RETURNS TRIGGER AS $$
DECLARE
    v_pk_column   TEXT := TG_ARGV[0];
    v_registro_id INT;
BEGIN
    IF TG_OP = 'INSERT' THEN
        v_registro_id := (to_jsonb(NEW) ->> v_pk_column)::INT;
        INSERT INTO bitacora (tabla_afectada, registro_afectado, accion, datos_nuevos)
        VALUES (TG_TABLE_NAME, v_registro_id, 'INSERT', to_jsonb(NEW));
        RETURN NEW;
    ELSIF TG_OP = 'UPDATE' THEN
        v_registro_id := (to_jsonb(NEW) ->> v_pk_column)::INT;
        INSERT INTO bitacora (tabla_afectada, registro_afectado, accion, datos_anteriores, datos_nuevos)
        VALUES (TG_TABLE_NAME, v_registro_id, 'UPDATE', to_jsonb(OLD), to_jsonb(NEW));
        RETURN NEW;
    ELSIF TG_OP = 'DELETE' THEN
        v_registro_id := (to_jsonb(OLD) ->> v_pk_column)::INT;
        INSERT INTO bitacora (tabla_afectada, registro_afectado, accion, datos_anteriores)
        VALUES (TG_TABLE_NAME, v_registro_id, 'DELETE', to_jsonb(OLD));
        RETURN OLD;
    END IF;
    RETURN NULL;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_bitacora_pedido
    AFTER INSERT OR UPDATE OR DELETE ON pedido
    FOR EACH ROW EXECUTE FUNCTION registrar_bitacora('id_pedido');

CREATE TRIGGER trg_bitacora_cliente
    AFTER INSERT OR UPDATE OR DELETE ON cliente
    FOR EACH ROW EXECUTE FUNCTION registrar_bitacora('id_cliente');

CREATE TRIGGER trg_bitacora_insumo
    AFTER INSERT OR UPDATE OR DELETE ON insumo
    FOR EACH ROW EXECUTE FUNCTION registrar_bitacora('id_insumo');

CREATE TRIGGER trg_bitacora_usuario
    AFTER INSERT OR UPDATE OR DELETE ON usuario
    FOR EACH ROW EXECUTE FUNCTION registrar_bitacora('id_usuario');

CREATE OR REPLACE FUNCTION actualizar_fecha_estado_pedido()
RETURNS TRIGGER AS $$
BEGIN
    IF NEW.estado_pedido IS DISTINCT FROM OLD.estado_pedido THEN
        NEW.fecha_ultimo_estado := CURRENT_TIMESTAMP;
    END IF;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_fecha_estado_pedido
    BEFORE UPDATE OF estado_pedido ON pedido
    FOR EACH ROW
    EXECUTE FUNCTION actualizar_fecha_estado_pedido();

CREATE OR REPLACE FUNCTION validar_fecha_entrega()
RETURNS TRIGGER AS $$
BEGIN
    IF NEW.fecha_entrega_estimada < CURRENT_DATE THEN
        RAISE EXCEPTION 'La fecha de entrega estimada (%) no puede ser anterior a hoy',
            NEW.fecha_entrega_estimada;
    END IF;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_validar_fecha_entrega
    BEFORE INSERT OR UPDATE OF fecha_entrega_estimada ON pedido
    FOR EACH ROW
    EXECUTE FUNCTION validar_fecha_entrega();

CREATE OR REPLACE FUNCTION validar_pago_saldo()
RETURNS TRIGGER AS $$
DECLARE
    v_saldo_pendiente DECIMAL(12, 2);
BEGIN
    SELECT saldo_pendiente INTO v_saldo_pendiente
    FROM pedido WHERE id_pedido = NEW.id_pedido;

    IF NEW.monto_pagado > v_saldo_pendiente THEN
        RAISE EXCEPTION 'El monto del pago (%) excede el saldo pendiente (%)',
            NEW.monto_pagado, v_saldo_pendiente;
    END IF;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_validar_pago_saldo
    BEFORE INSERT ON pago
    FOR EACH ROW
    EXECUTE FUNCTION validar_pago_saldo();

CREATE OR REPLACE FUNCTION aplicar_pago_a_pedido()
RETURNS TRIGGER AS $$
DECLARE
    v_total    DECIMAL(12, 2);
    v_anticipo DECIMAL(12, 2);
BEGIN
    UPDATE pedido
    SET monto_anticipo = monto_anticipo + NEW.monto_pagado
    WHERE id_pedido = NEW.id_pedido
    RETURNING total_pedido, monto_anticipo INTO v_total, v_anticipo;

    UPDATE pedido
    SET estado_pago = (CASE
            WHEN v_anticipo >= v_total THEN 'Pagado Total'
            WHEN v_anticipo > 0 THEN 'Anticipo 50%'
            ELSE 'Pendiente'
        END)::estado_pago_enum
    WHERE id_pedido = NEW.id_pedido;

    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_aplicar_pago
    AFTER INSERT ON pago
    FOR EACH ROW
    EXECUTE FUNCTION aplicar_pago_a_pedido();

CREATE OR REPLACE FUNCTION actualizar_stock_insumo()
RETURNS TRIGGER AS $$
DECLARE
    v_existencias DECIMAL(12, 2);
    v_stock_min   DECIMAL(12, 2);
BEGIN
    IF NEW.tipo_movimiento = 'Salida' THEN
        UPDATE insumo
        SET existencias_actuales = existencias_actuales - NEW.cantidad,
            ultima_actualizacion = CURRENT_TIMESTAMP
        WHERE id_insumo = NEW.id_insumo
        RETURNING existencias_actuales, stock_minimo INTO v_existencias, v_stock_min;

        IF v_existencias < 0 THEN
            RAISE EXCEPTION 'Movimiento de salida deja stock negativo para el insumo %',
                NEW.id_insumo;
        END IF;

        IF v_existencias <= v_stock_min THEN
            INSERT INTO bitacora (id_usuario, tabla_afectada, registro_afectado, accion, datos_nuevos)
            VALUES (
                NEW.id_usuario_solicitante, 'insumo', NEW.id_insumo, 'ALERTA',
                jsonb_build_object(
                    'mensaje', CASE WHEN v_existencias = 0 THEN 'Stock agotado' ELSE 'Stock bajo' END,
                    'stock_actual', v_existencias,
                    'stock_minimo', v_stock_min
                )
            );
        END IF;
    ELSIF NEW.tipo_movimiento = 'Entrada' THEN
        UPDATE insumo
        SET existencias_actuales = existencias_actuales + NEW.cantidad,
            ultima_actualizacion = CURRENT_TIMESTAMP
        WHERE id_insumo = NEW.id_insumo;
    END IF;

    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_actualizar_stock
    AFTER INSERT ON movimiento_inventario
    FOR EACH ROW
    EXECUTE FUNCTION actualizar_stock_insumo();

CREATE OR REPLACE FUNCTION actualizar_estado_diseno()
RETURNS TRIGGER AS $$
BEGIN
    IF NEW.estado_diseno = 'Aprobado' AND OLD.estado_diseno <> 'Aprobado' THEN
        NEW.fecha_aprobacion := CURRENT_TIMESTAMP;
        NEW.tiempo_respuesta_horas := EXTRACT(EPOCH FROM (CURRENT_TIMESTAMP - NEW.fecha_asignacion)) / 3600;

        UPDATE pedido
        SET estado_pedido = 'En Producción'
        WHERE id_pedido = NEW.id_pedido;

    ELSIF NEW.estado_diseno = 'Rechazado' AND OLD.estado_diseno <> 'Rechazado' THEN
        UPDATE pedido
        SET estado_pedido = 'Cancelado'
        WHERE id_pedido = NEW.id_pedido;
    END IF;

    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_actualizar_estado_diseno
    BEFORE UPDATE OF estado_diseno ON diseno
    FOR EACH ROW
    EXECUTE FUNCTION actualizar_estado_diseno();

CREATE OR REPLACE FUNCTION actualizar_estado_pedido_produccion(p_id_pedido INT)
RETURNS VOID AS $$
DECLARE
    v_etapas_pendientes INT;
    v_diseno_aprobado   BOOLEAN;
BEGIN
    SELECT COUNT(*) INTO v_etapas_pendientes
    FROM seguimiento_produccion
    WHERE id_pedido = p_id_pedido AND estado_etapa <> 'Completado';

    SELECT EXISTS (
        SELECT 1 FROM diseno WHERE id_pedido = p_id_pedido AND estado_diseno = 'Aprobado'
    ) INTO v_diseno_aprobado;

    IF v_etapas_pendientes = 0 AND v_diseno_aprobado THEN
        UPDATE pedido SET estado_pedido = 'Listo para Despacho' WHERE id_pedido = p_id_pedido;
    ELSE
        UPDATE pedido SET estado_pedido = 'En Producción' WHERE id_pedido = p_id_pedido;
    END IF;
END;
$$ LANGUAGE plpgsql;

CREATE OR REPLACE FUNCTION calcular_horas_etapa()
RETURNS TRIGGER AS $$
BEGIN
    IF NEW.estado_etapa = 'Completado' AND OLD.estado_etapa <> 'Completado' THEN
        NEW.fecha_fin := CURRENT_TIMESTAMP;
        NEW.horas_reales := EXTRACT(EPOCH FROM (CURRENT_TIMESTAMP - NEW.fecha_inicio)) / 3600;
        NEW.fecha_ultima_etapa := CURRENT_TIMESTAMP;
    END IF;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_calcular_horas_etapa
    BEFORE UPDATE OF estado_etapa ON seguimiento_produccion
    FOR EACH ROW
    EXECUTE FUNCTION calcular_horas_etapa();

CREATE OR REPLACE FUNCTION generar_stock_excedente()
RETURNS TRIGGER AS $$
DECLARE
    v_producto RECORD;
BEGIN
    IF NEW.estado_etapa = 'Completado' AND OLD.estado_etapa <> 'Completado' THEN
        IF NOT EXISTS (
            SELECT 1 FROM stock_producto
            WHERE id_pedido_origen = NEW.id_pedido AND motivo_ingreso LIKE 'Excedente de producción%'
        ) THEN
            IF NOT EXISTS (
                SELECT 1 FROM seguimiento_produccion sp
                WHERE sp.id_pedido = NEW.id_pedido AND sp.estado_etapa <> 'Completado'
            ) THEN
                FOR v_producto IN
                    SELECT vp.id_producto, dp.cantidad
                    FROM detalle_pedido dp
                    JOIN variante_producto vp ON dp.id_variante = vp.id_variante
                    WHERE dp.id_pedido = NEW.id_pedido
                LOOP
                    INSERT INTO stock_producto (
                        id_producto, id_pedido_origen, tipo_almacen, cantidad,
                        esta_personalizado, precio_remate, ubicacion_almacen, motivo_ingreso
                    ) VALUES (
                        v_producto.id_producto, NEW.id_pedido, 'Sobrante de Producción',
                        GREATEST(1, FLOOR(v_producto.cantidad * 0.05)::INT),
                        FALSE,
                        (SELECT precio_base * 0.7 FROM producto WHERE id_producto = v_producto.id_producto),
                        'Estante Producción',
                        'Excedente de producción del pedido ' || NEW.id_pedido
                    );
                END LOOP;
            END IF;
        END IF;

        PERFORM actualizar_estado_pedido_produccion(NEW.id_pedido);
    END IF;

    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_generar_stock_excedente
    AFTER UPDATE OF estado_etapa ON seguimiento_produccion
    FOR EACH ROW
    EXECUTE FUNCTION generar_stock_excedente();

CREATE OR REPLACE FUNCTION actualizar_precio_producto()
RETURNS TRIGGER AS $$
BEGIN
    IF NEW.precio_base <> OLD.precio_base AND OLD.precio_base > 0 THEN
        UPDATE variante_producto
        SET sobreprecio = ROUND(sobreprecio * (NEW.precio_base / OLD.precio_base), 2)
        WHERE id_producto = NEW.id_producto;
    END IF;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_actualizar_precio_variantes
    AFTER UPDATE OF precio_base ON producto
    FOR EACH ROW
    EXECUTE FUNCTION actualizar_precio_producto();

CREATE OR REPLACE FUNCTION actualizar_estado_entrega()
RETURNS TRIGGER AS $$
BEGIN
    IF NEW.estado_despacho = 'Entregado' AND OLD.estado_despacho <> 'Entregado' THEN
        NEW.fecha_entregado := CURRENT_TIMESTAMP;
        UPDATE pedido SET estado_pedido = 'Entregado' WHERE id_pedido = NEW.id_pedido;
    END IF;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_actualizar_estado_entrega
    BEFORE UPDATE OF estado_despacho ON despacho_agenda
    FOR EACH ROW
    EXECUTE FUNCTION actualizar_estado_entrega();
