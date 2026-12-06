-- =====================================================================
-- CRECONF - V10__despacho_facturacion_y_reportes.sql
--
-- Despacho:
--  1. Se podia marcar un despacho como 'Entregado' con saldo pendiente:
--     la mercaderia salia sin cobrar el resto. AHORA exige saldo 0.
--  2. Un despacho entregado podia volver a otro estado. AHORA es final.
--  3. semana_agenda / dia_semana se calculaban en INGLES ('Wednesday')
--     y la semana mezclaba numero ISO con año calendario (fallaba entre
--     fin e inicio de año). AHORA: dia en español, semana ISO, hora de
--     Bolivia, calculado por trigger al programar o reprogramar.
--
-- Facturacion:
--  4. id_pedido era UNIQUE en factura: si se ANULABA una factura por un
--     error, ya no se podia emitir la correcta. AHORA solo puede haber
--     UNA factura EMITIDA por pedido; las anuladas quedan de historial.
--  5. Anular no dejaba rastro de por que. AHORA exige motivo y fecha.
--
-- Reportes:
--  6. El ranking de asesores sumaba pedidos CANCELADOS como ventas.
--  7. reporte_produccion_periodo: contaba como "producido" un pedido con
--     UNA etapa completa, agrupaba por fecha de ingreso (no de termino),
--     excluia el ultimo dia del rango y su "eficiencia" comparaba horas
--     de una etapa contra el tiempo total del producto. Se reescribe.
--  8. Nuevo reporte_ventas_mensuales: vendido vs. cobrado por mes.
-- =====================================================================

-- ---------------------------------------------------------------------
-- Despacho
-- ---------------------------------------------------------------------
CREATE OR REPLACE FUNCTION calcular_agenda_despacho()
RETURNS TRIGGER AS $$
DECLARE
    v_local TIMESTAMP := NEW.fecha_programada AT TIME ZONE 'America/La_Paz';
BEGIN
    NEW.semana_agenda := 'Semana ' || TO_CHAR(v_local, 'IW') || '-' || TO_CHAR(v_local, 'IYYY');
    NEW.dia_semana := (ARRAY['Domingo', 'Lunes', 'Martes', 'Miércoles', 'Jueves', 'Viernes', 'Sábado'])
                      [EXTRACT(DOW FROM v_local)::INT + 1];
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_calcular_agenda_despacho
    BEFORE INSERT OR UPDATE OF fecha_programada ON despacho_agenda
    FOR EACH ROW EXECUTE FUNCTION calcular_agenda_despacho();

-- recalcular las agendas existentes con el formato nuevo
UPDATE despacho_agenda SET fecha_programada = fecha_programada;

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

        NEW.fecha_entregado := CURRENT_TIMESTAMP;
        UPDATE pedido
        SET estado_pedido = 'Entregado'
        WHERE id_pedido = NEW.id_pedido
          AND estado_pedido = 'Listo para Despacho';
    END IF;

    RETURN NEW;
END;
$$ LANGUAGE plpgsql;
-- (trg_actualizar_estado_entrega ya apunta a esta funcion)

-- ---------------------------------------------------------------------
-- Facturacion
-- ---------------------------------------------------------------------
ALTER TABLE factura DROP CONSTRAINT factura_id_pedido_key;
CREATE UNIQUE INDEX ux_factura_pedido_emitida ON factura (id_pedido) WHERE estado = 'Emitida';
CREATE INDEX idx_factura_pedido ON factura (id_pedido);

ALTER TABLE factura
    ADD COLUMN motivo_anulacion TEXT,
    ADD COLUMN fecha_anulacion  TIMESTAMPTZ,
    ADD CONSTRAINT ck_factura_anulacion
        CHECK (estado <> 'Anulada' OR (motivo_anulacion IS NOT NULL AND fecha_anulacion IS NOT NULL));

CREATE OR REPLACE PROCEDURE generar_factura(
    p_id_pedido           INT,
    p_nit_razon_social    VARCHAR,
    p_monto_total         DECIMAL DEFAULT NULL,
    p_cuf                 VARCHAR DEFAULT NULL
)
LANGUAGE plpgsql
AS $$
DECLARE
    v_nro_factura VARCHAR;
    v_total       DECIMAL;
    v_estado      estado_pedido_enum;
BEGIN
    SELECT total_pedido, estado_pedido INTO v_total, v_estado FROM pedido WHERE id_pedido = p_id_pedido;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'Pedido % no encontrado', p_id_pedido;
    END IF;
    IF v_estado = 'Cancelado' THEN
        RAISE EXCEPTION 'El pedido % esta cancelado; no se factura', p_id_pedido;
    END IF;
    IF EXISTS (SELECT 1 FROM factura WHERE id_pedido = p_id_pedido AND estado = 'Emitida') THEN
        RAISE EXCEPTION 'El pedido % ya tiene una factura emitida (anulala primero si hay que corregirla)', p_id_pedido;
    END IF;

    v_nro_factura := 'FAC-' || TO_CHAR(CURRENT_DATE, 'YYYY') || '-' ||
        LPAD((
            SELECT COALESCE(MAX(CAST(SUBSTRING(nro_factura FROM 'FAC-[0-9]{4}-([0-9]+)$') AS INT)), 0) + 1
            FROM factura
            WHERE nro_factura LIKE 'FAC-' || TO_CHAR(CURRENT_DATE, 'YYYY') || '-%'
        )::TEXT, 4, '0');

    INSERT INTO factura (id_pedido, nro_factura, cuf, nit_razon_social, monto_total, fecha_emision, estado)
    VALUES (
        p_id_pedido, v_nro_factura,
        COALESCE(p_cuf, 'CUF-' || MD5(v_nro_factura || CURRENT_TIMESTAMP::TEXT)),
        p_nit_razon_social, COALESCE(p_monto_total, v_total), CURRENT_TIMESTAMP, 'Emitida'
    );
END;
$$;

-- ---------------------------------------------------------------------
-- Reportes
-- ---------------------------------------------------------------------
CREATE OR REPLACE VIEW vista_ranking_asesores AS
SELECT e.id_empleado, u.nombre AS asesor, COUNT(p.id_pedido) AS total_pedidos,
       COALESCE(SUM(p.total_pedido), 0) AS total_vendido
FROM empleado e
JOIN usuario u ON e.id_usuario = u.id_usuario
LEFT JOIN pedido p ON p.id_asesor = e.id_empleado AND p.estado_pedido <> 'Cancelado'
WHERE e.area_responsable = 'Ventas' OR e.id_empleado IN (SELECT DISTINCT id_asesor FROM pedido)
GROUP BY e.id_empleado, u.nombre
ORDER BY total_vendido DESC;

DROP FUNCTION IF EXISTS reporte_produccion_periodo(DATE, DATE);

-- Pedidos TERMINADOS (etapa 'Terminado' completada) en el rango, por mes
-- de termino. Horas = suma de las horas reales de sus etapas.
CREATE FUNCTION reporte_produccion_periodo(
    p_fecha_inicio DATE,
    p_fecha_fin    DATE
) RETURNS TABLE (
    periodo                    VARCHAR,
    pedidos_terminados         BIGINT,
    prendas_producidas         BIGINT,
    horas_promedio_por_pedido  DECIMAL,
    horas_por_prenda           DECIMAL
) LANGUAGE plpgsql AS $$
BEGIN
    RETURN QUERY
    WITH terminados AS (
        SELECT sp.id_pedido,
               TO_CHAR(sp.fecha_fin AT TIME ZONE 'America/La_Paz', 'YYYY-MM') AS mes
        FROM seguimiento_produccion sp
        WHERE sp.etapa_produccion = 'Terminado'
          AND sp.estado_etapa = 'Completado'
          AND (sp.fecha_fin AT TIME ZONE 'America/La_Paz')::DATE BETWEEN p_fecha_inicio AND p_fecha_fin
    ),
    horas AS (
        SELECT sp.id_pedido, SUM(sp.horas_reales) AS horas
        FROM seguimiento_produccion sp
        WHERE sp.id_pedido IN (SELECT id_pedido FROM terminados) AND sp.estado_etapa = 'Completado'
        GROUP BY sp.id_pedido
    )
    SELECT t.mes::VARCHAR,
           COUNT(*)::BIGINT,
           SUM(p.prendas_a_entregar)::BIGINT,
           ROUND(AVG(h.horas)::NUMERIC, 2),
           ROUND((SUM(h.horas) / NULLIF(SUM(p.prendas_a_entregar), 0))::NUMERIC, 2)
    FROM terminados t
    JOIN pedido p ON p.id_pedido = t.id_pedido
    LEFT JOIN horas h ON h.id_pedido = t.id_pedido
    GROUP BY t.mes
    ORDER BY t.mes DESC;
END;
$$;

-- Vendido (pedidos no cancelados, por mes de ingreso) vs cobrado (pagos
-- verificados, por mes de pago).
CREATE FUNCTION reporte_ventas_mensuales(
    p_anio INT DEFAULT EXTRACT(YEAR FROM CURRENT_DATE)::INT
) RETURNS TABLE (
    mes             VARCHAR,
    pedidos         BIGINT,
    prendas         BIGINT,
    total_vendido   DECIMAL,
    total_cobrado   DECIMAL
) LANGUAGE sql AS $$
    WITH meses AS (
        SELECT TO_CHAR(make_date(p_anio, m, 1), 'YYYY-MM') AS mes FROM generate_series(1, 12) AS m
    ),
    ventas AS (
        SELECT TO_CHAR(fecha_ingreso AT TIME ZONE 'America/La_Paz', 'YYYY-MM') AS mes,
               COUNT(*) AS pedidos, SUM(prendas_a_entregar) AS prendas, SUM(total_pedido) AS vendido
        FROM pedido
        WHERE estado_pedido <> 'Cancelado'
          AND EXTRACT(YEAR FROM fecha_ingreso AT TIME ZONE 'America/La_Paz') = p_anio
        GROUP BY 1
    ),
    cobros AS (
        SELECT TO_CHAR(fecha_pago AT TIME ZONE 'America/La_Paz', 'YYYY-MM') AS mes, SUM(monto_pagado) AS cobrado
        FROM pago
        WHERE estado_confirmacion = 'Verificado'
          AND EXTRACT(YEAR FROM fecha_pago AT TIME ZONE 'America/La_Paz') = p_anio
        GROUP BY 1
    )
    SELECT m.mes::VARCHAR,
           COALESCE(v.pedidos, 0)::BIGINT,
           COALESCE(v.prendas, 0)::BIGINT,
           COALESCE(v.vendido, 0)::DECIMAL,
           COALESCE(c.cobrado, 0)::DECIMAL
    FROM meses m
    LEFT JOIN ventas v ON v.mes = m.mes
    LEFT JOIN cobros c ON c.mes = m.mes
    ORDER BY m.mes;
$$;
