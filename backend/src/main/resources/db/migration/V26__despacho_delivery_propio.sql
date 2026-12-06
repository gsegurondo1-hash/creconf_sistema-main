-- =====================================================================
-- CRECONF - V26__despacho_delivery_propio.sql  (Fase 3.8)
--
-- Delivery propio y envios nacionales:
--  1. Al salir (En Transito) se guarda la hora en que el pedido se entrega
--     al repartidor (fecha_salida), el repartidor y, en envios nacionales,
--     el numero de guia de la empresa de transporte.
--  2. Al entregar: quien recibio (nombre y documento), que usuario registro
--     la entrega y un numero de constancia CE-AAAA-NNNN (unico).
--  3. fecha_entregado la puede mandar la aplicacion (hora del sistema);
--     si no la manda, el trigger sigue poniendo CURRENT_TIMESTAMP.
--  El tiempo en ruta = fecha_entregado - fecha_salida (se calcula al leer).
-- =====================================================================

ALTER TABLE despacho_agenda
    ADD COLUMN repartidor          VARCHAR(100),
    ADD COLUMN fecha_salida        TIMESTAMPTZ,
    ADD COLUMN nro_guia            VARCHAR(60),
    ADD COLUMN recibido_por        VARCHAR(150),
    ADD COLUMN documento_recibe    VARCHAR(30),
    ADD COLUMN id_usuario_entrega  INT,
    ADD COLUMN nro_constancia      VARCHAR(20),
    ADD CONSTRAINT fk_despacho_usuario_entrega FOREIGN KEY (id_usuario_entrega) REFERENCES usuario (id_usuario),
    ADD CONSTRAINT ux_despacho_constancia UNIQUE (nro_constancia),
    ADD CONSTRAINT ck_despacho_salida_antes_de_entrega
        CHECK (fecha_salida IS NULL OR fecha_entregado IS NULL OR fecha_entregado >= fecha_salida),
    ADD CONSTRAINT ck_despacho_retiro_no_sale
        CHECK (tipo_entrega <> 'Retiro en Almacén' OR fecha_salida IS NULL);

CREATE OR REPLACE FUNCTION actualizar_estado_entrega()
RETURNS TRIGGER AS $$
DECLARE
    v_saldo  DECIMAL(12, 2);
    v_hoja   VARCHAR;
BEGIN
    IF OLD.estado_despacho = 'Entregado' AND NEW.estado_despacho <> 'Entregado' THEN
        RAISE EXCEPTION 'El despacho del pedido % ya fue entregado y no puede cambiar de estado', NEW.id_pedido;
    END IF;

    IF NEW.estado_despacho = 'Entregado' AND OLD.estado_despacho <> 'Entregado' THEN
        SELECT saldo_pendiente, nro_hoja INTO v_saldo, v_hoja FROM pedido WHERE id_pedido = NEW.id_pedido;
        IF v_saldo > 0 THEN
            RAISE EXCEPTION 'El pedido % tiene un saldo pendiente de % Bs; se cobra antes de entregar', v_hoja, v_saldo;
        END IF;

        NEW.fecha_entregado := COALESCE(NEW.fecha_entregado, CURRENT_TIMESTAMP);
        UPDATE pedido
        SET estado_pedido = 'Entregado'
        WHERE id_pedido = NEW.id_pedido
          AND estado_pedido = 'Listo para Despacho';
    END IF;

    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE INDEX idx_despacho_fecha_entregado ON despacho_agenda (fecha_entregado);
