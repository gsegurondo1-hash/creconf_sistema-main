-- =====================================================================
-- CRECONF - V6__pagos_con_verificacion.sql
--
-- Corrige la logica de pagos (bug encontrado al construir el Ciclo 2):
--
--  1. El trigger viejo sumaba el pago al anticipo del pedido apenas se
--     INSERTABA, aunque estuviera 'Pendiente' de verificacion. Un QR
--     sin verificar ya contaba como pagado, y si luego se rechazaba no
--     habia forma de revertirlo.
--     AHORA: solo cuenta cuando el pago queda 'Verificado' (al insertar
--     un pago en efectivo, o al verificar un QR). Si un pago verificado
--     pasa a 'Rechazado', se descuenta automaticamente.
--
--  2. La validacion de saldo ignoraba los pagos pendientes: dos QR
--     simultaneos por el saldo completo pasaban ambos.
--     AHORA: saldo disponible = saldo_pendiente - pagos en verificacion,
--     y se bloquea la fila del pedido (FOR UPDATE) mientras se valida.
--
--  3. estado_pago pasa a 'Anticipo 50%' solo cuando realmente se cubre
--     al menos el 50% del total (antes bastaba con 1 Bs). Es la misma
--     regla que exige el backend para pasar un pedido a produccion.
--
--  4. registrar_pedido recibia p_monto_anticipo y lo escribia directo en
--     el pedido; si despues se registraba el pago real de ese anticipo,
--     se sumaba DOS veces (el pedido demo quedaba con 6500 de anticipo
--     y un solo pago de 3250). AHORA: el anticipo SOLO sale de pagos
--     verificados, y total/prendas se calculan desde los detalles.
--     Se reparan los datos existentes con esa misma regla.
--
-- No se editan V2/V3 porque Flyway ya puede haberlas aplicado (checksum).
-- =====================================================================

-- ---------------------------------------------------------------------
-- 1) Quitar el trigger viejo ANTES de ajustar datos (para no disparar
--    la logica nueva sobre pagos que ya fueron sumados).
-- ---------------------------------------------------------------------
DROP TRIGGER IF EXISTS trg_aplicar_pago ON pago;

-- Todos los pagos existentes ya fueron sumados por el trigger viejo;
-- se marcan como Verificado para que el dato quede coherente con la
-- regla nueva (pago sumado <=> pago verificado).
UPDATE pago
SET estado_confirmacion = 'Verificado'
WHERE estado_confirmacion = 'Pendiente';

-- Invariante: monto_anticipo = suma de pagos verificados del pedido.
UPDATE pedido p
SET monto_anticipo = v.total_verificado
FROM (
    SELECT pe.id_pedido,
           COALESCE(SUM(pa.monto_pagado) FILTER (WHERE pa.estado_confirmacion = 'Verificado'), 0) AS total_verificado
    FROM pedido pe
    LEFT JOIN pago pa ON pa.id_pedido = pe.id_pedido
    GROUP BY pe.id_pedido
) v
WHERE p.id_pedido = v.id_pedido
  AND p.monto_anticipo <> v.total_verificado;

-- ---------------------------------------------------------------------
-- 2) Validacion de saldo considerando pagos en verificacion.
--    (trg_validar_pago_saldo ya existe y apunta a esta funcion)
-- ---------------------------------------------------------------------
CREATE OR REPLACE FUNCTION validar_pago_saldo()
RETURNS TRIGGER AS $$
DECLARE
    v_saldo_pendiente  DECIMAL(12, 2);
    v_en_verificacion  DECIMAL(12, 2);
    v_estado_pedido    estado_pedido_enum;
BEGIN
    SELECT saldo_pendiente, estado_pedido
      INTO v_saldo_pendiente, v_estado_pedido
    FROM pedido
    WHERE id_pedido = NEW.id_pedido
    FOR UPDATE;

    IF NOT FOUND THEN
        RAISE EXCEPTION 'Pedido % no encontrado', NEW.id_pedido;
    END IF;

    IF v_estado_pedido = 'Cancelado' THEN
        RAISE EXCEPTION 'No se pueden registrar pagos en un pedido cancelado (%)', NEW.id_pedido;
    END IF;

    SELECT COALESCE(SUM(monto_pagado), 0)
      INTO v_en_verificacion
    FROM pago
    WHERE id_pedido = NEW.id_pedido
      AND estado_confirmacion = 'Pendiente';

    IF NEW.monto_pagado > v_saldo_pendiente - v_en_verificacion THEN
        RAISE EXCEPTION 'El monto del pago (%) excede el saldo disponible: saldo %, en verificacion %',
            NEW.monto_pagado, v_saldo_pendiente, v_en_verificacion;
    END IF;

    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

-- ---------------------------------------------------------------------
-- 3) Aplicar / revertir pagos segun su verificacion. Un solo UPDATE
--    (antes eran dos), asi la bitacora del pedido registra un evento
--    por pago y no dos.
-- ---------------------------------------------------------------------
CREATE OR REPLACE FUNCTION aplicar_pago_a_pedido()
RETURNS TRIGGER AS $$
DECLARE
    v_delta DECIMAL(12, 2) := 0;
BEGIN
    IF TG_OP = 'INSERT' THEN
        IF NEW.estado_confirmacion = 'Verificado' THEN
            v_delta := NEW.monto_pagado;
        END IF;
    ELSIF TG_OP = 'UPDATE' THEN
        IF NEW.estado_confirmacion = 'Verificado' AND OLD.estado_confirmacion <> 'Verificado' THEN
            v_delta := NEW.monto_pagado;
        ELSIF OLD.estado_confirmacion = 'Verificado' AND NEW.estado_confirmacion <> 'Verificado' THEN
            v_delta := -OLD.monto_pagado;
        END IF;
    END IF;

    IF v_delta = 0 THEN
        RETURN NEW;
    END IF;

    UPDATE pedido p
    SET monto_anticipo = p.monto_anticipo + v_delta,
        estado_pago = (CASE
                WHEN p.monto_anticipo + v_delta >= p.total_pedido       THEN 'Pagado Total'
                WHEN (p.monto_anticipo + v_delta) * 2 >= p.total_pedido THEN 'Anticipo 50%'
                ELSE 'Pendiente'
            END)::estado_pago_enum
    WHERE p.id_pedido = NEW.id_pedido;

    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_aplicar_pago
    AFTER INSERT OR UPDATE OF estado_confirmacion ON pago
    FOR EACH ROW
    EXECUTE FUNCTION aplicar_pago_a_pedido();

-- Recalcular estado_pago de los pedidos existentes con la regla del 50%
-- (solo las filas que cambian, para no llenar la bitacora de ruido).
UPDATE pedido p
SET estado_pago = (CASE
        WHEN p.monto_anticipo >= p.total_pedido       THEN 'Pagado Total'
        WHEN p.monto_anticipo * 2 >= p.total_pedido   THEN 'Anticipo 50%'
        ELSE 'Pendiente'
    END)::estado_pago_enum
WHERE p.estado_pago IS DISTINCT FROM (CASE
        WHEN p.monto_anticipo >= p.total_pedido       THEN 'Pagado Total'
        WHEN p.monto_anticipo * 2 >= p.total_pedido   THEN 'Anticipo 50%'
        ELSE 'Pendiente'
    END)::estado_pago_enum;

-- ---------------------------------------------------------------------
-- 4) procesar_pago: el efectivo se recibe en mano -> entra Verificado.
--    El QR entra Pendiente hasta que alguien lo verifique.
-- ---------------------------------------------------------------------
CREATE OR REPLACE PROCEDURE procesar_pago(
    p_id_pedido           INT,
    p_monto               DECIMAL,
    p_tipo_pago           VARCHAR,
    p_metodo_pago         VARCHAR,
    p_comprobante_url     TEXT DEFAULT NULL,
    p_nro_comprobante_qr  VARCHAR DEFAULT NULL
)
LANGUAGE plpgsql
AS $$
BEGIN
    INSERT INTO pago (
        id_pedido, monto_pagado, tipo_pago, metodo_pago,
        comprobante_url, nro_comprobante_qr, estado_confirmacion
    ) VALUES (
        p_id_pedido, p_monto, p_tipo_pago, p_metodo_pago,
        p_comprobante_url, p_nro_comprobante_qr,
        (CASE WHEN p_metodo_pago = 'Efectivo' THEN 'Verificado' ELSE 'Pendiente' END)::estado_confirmacion_pago
    );
END;
$$;

-- ---------------------------------------------------------------------
-- 5) Indice parcial para el panel "pagos por verificar" y para la
--    suma de pagos en verificacion dentro de validar_pago_saldo().
-- ---------------------------------------------------------------------
CREATE INDEX IF NOT EXISTS idx_pago_pendientes
    ON pago (id_pedido)
    WHERE estado_confirmacion = 'Pendiente';

-- ---------------------------------------------------------------------
-- 6) registrar_pedido sin anticipo "a mano": total y prendas se
--    calculan desde los detalles; el anticipo llega solo por pagos.
--    Se elimina la firma vieja (cambiar parametros en PL/pgSQL crea una
--    sobrecarga nueva en vez de reemplazar).
-- ---------------------------------------------------------------------
DROP PROCEDURE IF EXISTS registrar_pedido(VARCHAR, INT, INT, VARCHAR, DATE, DECIMAL, DECIMAL, INT, TEXT, JSONB);

CREATE OR REPLACE PROCEDURE registrar_pedido(
    p_nro_hoja        VARCHAR,
    p_id_cliente      INT,
    p_id_asesor       INT,
    p_linea           VARCHAR,
    p_fecha_entrega   DATE,
    p_observaciones   TEXT,
    p_detalles        JSONB
)
LANGUAGE plpgsql
AS $$
DECLARE
    v_id_pedido INT;
    v_total     DECIMAL(12, 2);
    v_prendas   INT;
BEGIN
    IF p_detalles IS NULL OR jsonb_array_length(p_detalles) = 0 THEN
        RAISE EXCEPTION 'El pedido % no tiene detalles', p_nro_hoja;
    END IF;

    SELECT SUM((d ->> 'cantidad')::INT * (d ->> 'precio_unitario')::DECIMAL),
           SUM((d ->> 'cantidad')::INT)
      INTO v_total, v_prendas
    FROM jsonb_array_elements(p_detalles) AS d;

    INSERT INTO pedido (
        nro_hoja, id_cliente, id_asesor, linea, fecha_entrega_estimada,
        total_pedido, prendas_a_entregar, observaciones
    ) VALUES (
        p_nro_hoja, p_id_cliente, p_id_asesor, p_linea, p_fecha_entrega,
        v_total, v_prendas, p_observaciones
    ) RETURNING id_pedido INTO v_id_pedido;

    INSERT INTO detalle_pedido (id_pedido, id_variante, cantidad, precio_unitario)
    SELECT v_id_pedido,
           (d ->> 'id_variante')::INT,
           (d ->> 'cantidad')::INT,
           (d ->> 'precio_unitario')::DECIMAL
    FROM jsonb_array_elements(p_detalles) AS d;
END;
$$;

-- ---------------------------------------------------------------------
-- 7) Un mismo comprobante QR no puede registrarse dos veces (doble carga
--    por error o reuso de un comprobante). Se excluyen los rechazados
--    para poder corregir un registro equivocado.
-- ---------------------------------------------------------------------
CREATE UNIQUE INDEX IF NOT EXISTS ux_pago_comprobante_qr
    ON pago (nro_comprobante_qr)
    WHERE nro_comprobante_qr IS NOT NULL AND estado_confirmacion <> 'Rechazado';
