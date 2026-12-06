-- =====================================================================
-- CRECONF - V3__procedimientos_y_reportes.sql
-- =====================================================================

CREATE OR REPLACE PROCEDURE registrar_pedido(
    p_nro_hoja             VARCHAR,
    p_id_cliente           INT,
    p_id_asesor            INT,
    p_linea                VARCHAR,
    p_fecha_entrega        DATE,
    p_total_pedido         DECIMAL,
    p_monto_anticipo       DECIMAL,
    p_prendas_a_entregar   INT,
    p_observaciones        TEXT,
    p_detalles             JSONB
)
LANGUAGE plpgsql
AS $$
DECLARE
    v_id_pedido INT;
    v_detalle   JSONB;
BEGIN
    INSERT INTO pedido (
        nro_hoja, id_cliente, id_asesor, linea, fecha_entrega_estimada,
        total_pedido, monto_anticipo, prendas_a_entregar, observaciones
    ) VALUES (
        p_nro_hoja, p_id_cliente, p_id_asesor, p_linea, p_fecha_entrega,
        p_total_pedido, p_monto_anticipo, p_prendas_a_entregar, p_observaciones
    ) RETURNING id_pedido INTO v_id_pedido;

    FOR v_detalle IN SELECT * FROM jsonb_array_elements(p_detalles)
    LOOP
        INSERT INTO detalle_pedido (id_pedido, id_variante, cantidad, precio_unitario)
        VALUES (
            v_id_pedido,
            (v_detalle ->> 'id_variante')::INT,
            (v_detalle ->> 'cantidad')::INT,
            (v_detalle ->> 'precio_unitario')::DECIMAL
        );
    END LOOP;

    RAISE NOTICE 'Pedido % registrado con ID %', p_nro_hoja, v_id_pedido;
END;
$$;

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
        p_comprobante_url, p_nro_comprobante_qr, 'Pendiente'
    );

    RAISE NOTICE 'Pago de % registrado para pedido %', p_monto, p_id_pedido;
END;
$$;

CREATE OR REPLACE PROCEDURE actualizar_estado_produccion(
    p_id_pedido       INT,
    p_etapa           etapa_produccion_enum,
    p_id_empleado     INT,
    p_estado_etapa    estado_etapa_enum DEFAULT 'En Proceso',
    p_observaciones   TEXT DEFAULT NULL
)
LANGUAGE plpgsql
AS $$
DECLARE
    v_id_seguimiento INT;
BEGIN
    SELECT id_seguimiento INTO v_id_seguimiento
    FROM seguimiento_produccion
    WHERE id_pedido = p_id_pedido
      AND etapa_produccion = p_etapa
      AND estado_etapa <> 'Completado'
    ORDER BY fecha_inicio DESC
    LIMIT 1;

    IF v_id_seguimiento IS NULL THEN
        INSERT INTO seguimiento_produccion (
            id_pedido, etapa_produccion, id_empleado_responsable,
            estado_etapa, observaciones
        ) VALUES (
            p_id_pedido, p_etapa, p_id_empleado, p_estado_etapa, p_observaciones
        );
    ELSE
        UPDATE seguimiento_produccion
        SET estado_etapa = p_estado_etapa,
            observaciones = COALESCE(p_observaciones, observaciones)
        WHERE id_seguimiento = v_id_seguimiento;
    END IF;

    RAISE NOTICE 'Etapa % actualizada para pedido %', p_etapa, p_id_pedido;
END;
$$;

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
BEGIN
    SELECT total_pedido INTO v_total FROM pedido WHERE id_pedido = p_id_pedido;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'Pedido % no encontrado', p_id_pedido;
    END IF;

    IF EXISTS (SELECT 1 FROM factura WHERE id_pedido = p_id_pedido) THEN
        RAISE EXCEPTION 'Ya existe una factura para el pedido %', p_id_pedido;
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

    RAISE NOTICE 'Factura % generada para pedido %', v_nro_factura, p_id_pedido;
END;
$$;

CREATE OR REPLACE PROCEDURE registrar_despacho(
    p_id_pedido            INT,
    p_tipo_entrega         tipo_entrega_enum,
    p_id_usuario           INT,
    p_ciudad_destino       VARCHAR,
    p_direccion_destino    TEXT,
    p_fecha_programada     TIMESTAMPTZ,
    p_empresa_transporte   VARCHAR DEFAULT NULL
)
LANGUAGE plpgsql
AS $$
DECLARE
    v_estado_pedido estado_pedido_enum;
BEGIN
    SELECT estado_pedido INTO v_estado_pedido FROM pedido WHERE id_pedido = p_id_pedido;

    IF v_estado_pedido IS DISTINCT FROM 'Listo para Despacho' THEN
        RAISE EXCEPTION 'El pedido no está listo para despacho (estado actual: %)', v_estado_pedido;
    END IF;

    IF EXISTS (SELECT 1 FROM despacho_agenda WHERE id_pedido = p_id_pedido) THEN
        RAISE EXCEPTION 'Ya existe una agenda de despacho para el pedido %', p_id_pedido;
    END IF;

    INSERT INTO despacho_agenda (
        id_pedido, id_usuario_registra, tipo_entrega, empresa_transporte,
        ciudad_destino, direccion_destino, fecha_programada,
        semana_agenda, dia_semana, estado_despacho
    ) VALUES (
        p_id_pedido, p_id_usuario, p_tipo_entrega, p_empresa_transporte,
        p_ciudad_destino, p_direccion_destino, p_fecha_programada,
        'Semana ' || EXTRACT(WEEK FROM p_fecha_programada) || '-' || EXTRACT(YEAR FROM p_fecha_programada),
        TO_CHAR(p_fecha_programada, 'Day'),
        'Programado'
    );

    RAISE NOTICE 'Despacho registrado para pedido %, programado para %', p_id_pedido, p_fecha_programada;
END;
$$;

CREATE OR REPLACE PROCEDURE actualizar_inventario_compra(p_id_compra INT)
LANGUAGE plpgsql
AS $$
DECLARE
    v_detalle RECORD;
    v_solicitante INT;
BEGIN
    SELECT registrado_por INTO v_solicitante FROM compra WHERE id_compra = p_id_compra;

    FOR v_detalle IN
        SELECT id_insumo, cantidad FROM detalle_compra WHERE id_compra = p_id_compra
    LOOP
        INSERT INTO movimiento_inventario (id_insumo, id_usuario_solicitante, tipo_movimiento, cantidad, observaciones)
        VALUES (v_detalle.id_insumo, v_solicitante, 'Entrada', v_detalle.cantidad, 'Compra #' || p_id_compra);
    END LOOP;

    RAISE NOTICE 'Inventario actualizado para compra %', p_id_compra;
END;
$$;

CREATE OR REPLACE PROCEDURE registrar_reposicion(
    p_id_pedido            INT,
    p_id_producto          INT,
    p_id_empleado          INT,
    p_area_responsable     VARCHAR,
    p_etapa_falla          VARCHAR,
    p_cantidad             INT,
    p_detalle_fallo        TEXT,
    p_costo_estimado       DECIMAL DEFAULT 0.00,
    p_foto_evidencia_url   TEXT DEFAULT NULL
)
LANGUAGE plpgsql
AS $$
DECLARE
    v_id_reposicion INT;
BEGIN
    INSERT INTO reposicion (
        id_pedido, id_producto, id_empleado_reporta, area_responsable, etapa_falla,
        cantidad, detalle_fallo, foto_evidencia_url, costo_estimado, estado
    ) VALUES (
        p_id_pedido, p_id_producto, p_id_empleado, p_area_responsable, p_etapa_falla,
        p_cantidad, p_detalle_fallo, p_foto_evidencia_url, p_costo_estimado, 'Pendiente'
    ) RETURNING id_reposicion INTO v_id_reposicion;

    RAISE NOTICE 'Reposición % registrada para pedido %', v_id_reposicion, p_id_pedido;
END;
$$;

CREATE OR REPLACE FUNCTION reporte_produccion_periodo(
    p_fecha_inicio DATE,
    p_fecha_fin    DATE
) RETURNS TABLE (
    periodo                VARCHAR,
    pedidos_procesados     BIGINT,
    prendas_producidas     BIGINT,
    tiempo_promedio_horas  DECIMAL,
    eficiencia_porcentaje  DECIMAL
) LANGUAGE plpgsql AS $$
BEGIN
    RETURN QUERY
    WITH pedidos_completados AS (
        SELECT DISTINCT p.id_pedido, TO_CHAR(p.fecha_ingreso, 'YYYY-MM') AS mes, p.prendas_a_entregar
        FROM pedido p
        JOIN seguimiento_produccion sp ON p.id_pedido = sp.id_pedido
        WHERE p.fecha_ingreso BETWEEN p_fecha_inicio AND p_fecha_fin
          AND sp.estado_etapa = 'Completado'
    ),
    horas_por_pedido AS (
        SELECT p.id_pedido,
               AVG(sp.horas_reales) AS horas_prom,
               AVG(sp.horas_reales / NULLIF(tp.tiempo_produccion_horas, 0) * 100) AS eficiencia
        FROM pedido p
        JOIN seguimiento_produccion sp ON p.id_pedido = sp.id_pedido
        JOIN detalle_pedido dp ON p.id_pedido = dp.id_pedido
        JOIN variante_producto vp ON dp.id_variante = vp.id_variante
        JOIN producto pr ON vp.id_producto = pr.id_producto
        JOIN tipo_producto tp ON pr.id_tipo_producto = tp.id_tipo_producto
        WHERE sp.estado_etapa = 'Completado'
        GROUP BY p.id_pedido
    )
    SELECT pc.mes::VARCHAR,
           COUNT(DISTINCT pc.id_pedido),
           SUM(pc.prendas_a_entregar),
           ROUND(AVG(hp.horas_prom)::NUMERIC, 2),
           ROUND(AVG(hp.eficiencia)::NUMERIC, 2)
    FROM pedidos_completados pc
    LEFT JOIN horas_por_pedido hp ON hp.id_pedido = pc.id_pedido
    GROUP BY pc.mes
    ORDER BY pc.mes DESC;
END;
$$;

CREATE OR REPLACE FUNCTION reporte_rentabilidad_producto(
    p_anio INT DEFAULT EXTRACT(YEAR FROM CURRENT_DATE)::INT
) RETURNS TABLE (
    producto            VARCHAR,
    unidades_vendidas    BIGINT,
    ingresos_totales      DECIMAL,
    costo_produccion      DECIMAL,
    utilidad              DECIMAL,
    margen_utilidad        DECIMAL
) LANGUAGE plpgsql AS $$
BEGIN
    RETURN QUERY
    WITH costo_promedio_insumo AS (
        SELECT id_insumo, AVG(costo_unitario) AS costo_prom
        FROM detalle_compra
        GROUP BY id_insumo
    ),
    ventas AS (
        SELECT pr.id_producto, pr.nombre AS producto_nombre,
               SUM(dp.cantidad) AS unidades,
               SUM(dp.subtotal) AS ingresos
        FROM detalle_pedido dp
        JOIN variante_producto vp ON dp.id_variante = vp.id_variante
        JOIN producto pr ON vp.id_producto = pr.id_producto
        JOIN pedido p ON dp.id_pedido = p.id_pedido
        WHERE EXTRACT(YEAR FROM p.fecha_ingreso) = p_anio
          AND p.estado_pedido IN ('Entregado', 'Listo para Despacho')
        GROUP BY pr.id_producto, pr.nombre
    ),
    costos AS (
        SELECT ft.id_producto,
               SUM(ft.cantidad_estimada * COALESCE(cpi.costo_prom, 0)) AS costo_unitario_estimado
        FROM ficha_tecnica ft
        LEFT JOIN costo_promedio_insumo cpi ON ft.id_insumo = cpi.id_insumo
        GROUP BY ft.id_producto
    )
    SELECT
        v.producto_nombre,
        v.unidades,
        v.ingresos,
        ROUND(COALESCE(c.costo_unitario_estimado, 0) * v.unidades, 2) AS costo_produccion,
        ROUND(v.ingresos - COALESCE(c.costo_unitario_estimado, 0) * v.unidades, 2) AS utilidad,
        CASE WHEN v.ingresos > 0 THEN
            ROUND(((v.ingresos - COALESCE(c.costo_unitario_estimado, 0) * v.unidades) / v.ingresos * 100)::NUMERIC, 2)
        ELSE 0 END AS margen_utilidad
    FROM ventas v
    LEFT JOIN costos c ON v.id_producto = c.id_producto
    ORDER BY utilidad DESC;
END;
$$;

CREATE OR REPLACE VIEW vista_pedidos_por_estado AS
SELECT estado_pedido, COUNT(*) AS total
FROM pedido
GROUP BY estado_pedido;

CREATE OR REPLACE VIEW vista_ranking_asesores AS
SELECT e.id_empleado, u.nombre AS asesor, COUNT(p.id_pedido) AS total_pedidos,
       COALESCE(SUM(p.total_pedido), 0) AS total_vendido
FROM empleado e
JOIN usuario u ON e.id_usuario = u.id_usuario
LEFT JOIN pedido p ON p.id_asesor = e.id_empleado
WHERE e.area_responsable = 'Ventas' OR e.id_empleado IN (SELECT DISTINCT id_asesor FROM pedido)
GROUP BY e.id_empleado, u.nombre
ORDER BY total_vendido DESC;

CREATE OR REPLACE VIEW vista_pedidos_estancados AS
SELECT id_pedido, nro_hoja, estado_pedido, fecha_ultimo_estado,
       EXTRACT(DAY FROM CURRENT_TIMESTAMP - fecha_ultimo_estado) AS dias_sin_cambio
FROM pedido
WHERE estado_pedido NOT IN ('Entregado', 'Cancelado')
  AND fecha_ultimo_estado <= CURRENT_TIMESTAMP - INTERVAL '3 days';

CREATE OR REPLACE VIEW vista_alertas_inventario AS
SELECT id_insumo, codigo_sku, nombre, categoria, existencias_actuales, stock_minimo,
       CASE WHEN existencias_actuales = 0 THEN 'Agotado' ELSE 'Stock bajo' END AS nivel_alerta
FROM insumo
WHERE existencias_actuales <= stock_minimo;
