-- =====================================================================
-- CRECONF - V9__inventario_y_seguridad.sql
--
-- Seguridad:
--  1. La bitacora copiaba la fila completa de "usuario" (to_jsonb(NEW)),
--     o sea el HASH DE LA CONTRASEÑA quedaba guardado en la auditoria.
--     AHORA registrar_bitacora() acepta columnas a excluir y "usuario"
--     excluye password. Se limpian los registros ya existentes.
--  2. Las contraseñas demo se generaron con BCrypt costo 6 (gen_salt('bf')
--     por defecto). Se re-hashean con costo 10, igual que Spring Security.
--
-- Inventario y compras:
--  3. Un movimiento no sabia de que compra o pedido venia (solo un texto
--     'Compra #n'). Se agregan id_compra e id_pedido: trazabilidad y
--     proteccion contra aplicar dos veces la misma compra.
--  4. Una salida sin stock fallaba con un error tecnico del CHECK
--     ("violates check constraint"). AHORA bloquea la fila del insumo y
--     avisa cuanto hay y cuanto se pidio.
--  5. compra.total_compra nunca se calculaba (quedaba en 0). AHORA lo
--     mantiene la BD a partir de sus detalles.
--  6. actualizar_inventario_compra() podia llamarse dos veces y duplicar
--     el stock. AHORA es idempotente.
--  7. El reporte de rentabilidad promediaba costos unitarios sin pesar
--     cantidades y mezclando monedas (USD con BOB). AHORA usa costo
--     promedio ponderado en bolivianos (costo * tipo_cambio).
-- =====================================================================

-- ---------------------------------------------------------------------
-- 1) Bitacora sin datos sensibles
--    TG_ARGV[0] = columna PK; TG_ARGV[1..n] = columnas a excluir
-- ---------------------------------------------------------------------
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

    INSERT INTO bitacora (tabla_afectada, registro_afectado, accion, datos_anteriores, datos_nuevos)
    VALUES (TG_TABLE_NAME,
            (COALESCE(v_nuevo, v_anterior) ->> v_pk_column)::INT,
            TG_OP, v_anterior, v_nuevo);

    RETURN CASE WHEN TG_OP = 'DELETE' THEN OLD ELSE NEW END;
END;
$$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS trg_bitacora_usuario ON usuario;
CREATE TRIGGER trg_bitacora_usuario
    AFTER INSERT OR UPDATE OR DELETE ON usuario
    FOR EACH ROW EXECUTE FUNCTION registrar_bitacora('id_usuario', 'password');

UPDATE bitacora
SET datos_nuevos     = datos_nuevos - 'password',
    datos_anteriores = datos_anteriores - 'password'
WHERE tabla_afectada = 'usuario'
  AND (datos_nuevos ? 'password' OR datos_anteriores ? 'password');

-- ---------------------------------------------------------------------
-- 2) Contraseñas demo con costo BCrypt 10 (solo las que siguen siendo la
--    contraseña demo; si alguien ya la cambio, no se toca).
--    Se desactiva la bitacora del cambio masivo para no llenarla de ruido.
-- ---------------------------------------------------------------------
ALTER TABLE usuario DISABLE TRIGGER trg_bitacora_usuario;
UPDATE usuario
SET password = crypt('Creconf2026*', gen_salt('bf', 10))
WHERE password = crypt('Creconf2026*', password)
  AND password LIKE '$2a$06$%';
ALTER TABLE usuario ENABLE TRIGGER trg_bitacora_usuario;

-- ---------------------------------------------------------------------
-- 3) Trazabilidad de movimientos
-- ---------------------------------------------------------------------
ALTER TABLE movimiento_inventario
    ADD COLUMN id_compra INT REFERENCES compra (id_compra),
    ADD COLUMN id_pedido INT REFERENCES pedido (id_pedido);

CREATE INDEX idx_movimiento_compra ON movimiento_inventario (id_compra) WHERE id_compra IS NOT NULL;
CREATE INDEX idx_movimiento_pedido ON movimiento_inventario (id_pedido) WHERE id_pedido IS NOT NULL;

-- Un insumo entra una sola vez por compra, y sale una sola vez por pedido
-- (consumo de produccion). Asi aplicar dos veces la misma operacion falla.
CREATE UNIQUE INDEX ux_movimiento_compra_insumo
    ON movimiento_inventario (id_compra, id_insumo) WHERE id_compra IS NOT NULL;
CREATE UNIQUE INDEX ux_movimiento_pedido_insumo
    ON movimiento_inventario (id_pedido, id_insumo) WHERE id_pedido IS NOT NULL;

-- ---------------------------------------------------------------------
-- 4) Stock: salida con mensaje claro y fila bloqueada
-- ---------------------------------------------------------------------
CREATE OR REPLACE FUNCTION actualizar_stock_insumo()
RETURNS TRIGGER AS $$
DECLARE
    v_existencias DECIMAL(12, 2);
    v_stock_min   DECIMAL(12, 2);
    v_nombre      VARCHAR;
    v_unidad      VARCHAR;
BEGIN
    SELECT existencias_actuales, stock_minimo, nombre, unidad_medida
      INTO v_existencias, v_stock_min, v_nombre, v_unidad
    FROM insumo WHERE id_insumo = NEW.id_insumo
    FOR UPDATE;

    IF NEW.tipo_movimiento = 'Salida' THEN
        IF NEW.cantidad > v_existencias THEN
            RAISE EXCEPTION 'Stock insuficiente de %: hay % %, se pidieron %',
                v_nombre, v_existencias, v_unidad, NEW.cantidad;
        END IF;
        v_existencias := v_existencias - NEW.cantidad;
    ELSE
        v_existencias := v_existencias + NEW.cantidad;
    END IF;

    UPDATE insumo
    SET existencias_actuales = v_existencias,
        ultima_actualizacion = CURRENT_TIMESTAMP
    WHERE id_insumo = NEW.id_insumo;

    IF NEW.tipo_movimiento = 'Salida' AND v_existencias <= v_stock_min THEN
        INSERT INTO bitacora (id_usuario, tabla_afectada, registro_afectado, accion, datos_nuevos)
        VALUES (NEW.id_usuario_solicitante, 'insumo', NEW.id_insumo, 'ALERTA',
                jsonb_build_object(
                    'mensaje', CASE WHEN v_existencias = 0 THEN 'Stock agotado' ELSE 'Stock bajo' END,
                    'insumo', v_nombre,
                    'stock_actual', v_existencias,
                    'stock_minimo', v_stock_min));
    END IF;

    RETURN NEW;
END;
$$ LANGUAGE plpgsql;
-- (trg_actualizar_stock ya apunta a esta funcion)

-- ---------------------------------------------------------------------
-- 5) Total de la compra calculado por la BD
-- ---------------------------------------------------------------------
CREATE OR REPLACE FUNCTION recalcular_total_compra()
RETURNS TRIGGER AS $$
DECLARE
    v_id INT := CASE WHEN TG_OP = 'DELETE' THEN OLD.id_compra ELSE NEW.id_compra END;
BEGIN
    UPDATE compra
    SET total_compra = COALESCE((SELECT SUM(subtotal) FROM detalle_compra WHERE id_compra = v_id), 0)
    WHERE id_compra = v_id;
    RETURN NULL;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_recalcular_total_compra
    AFTER INSERT OR UPDATE OR DELETE ON detalle_compra
    FOR EACH ROW EXECUTE FUNCTION recalcular_total_compra();

UPDATE compra c
SET total_compra = COALESCE((SELECT SUM(subtotal) FROM detalle_compra d WHERE d.id_compra = c.id_compra), 0);

-- ---------------------------------------------------------------------
-- 6) Ingreso de una compra al inventario, una sola vez
-- ---------------------------------------------------------------------
CREATE OR REPLACE PROCEDURE actualizar_inventario_compra(p_id_compra INT)
LANGUAGE plpgsql
AS $$
DECLARE
    v_solicitante INT;
BEGIN
    SELECT registrado_por INTO v_solicitante FROM compra WHERE id_compra = p_id_compra;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'Compra % no encontrada', p_id_compra;
    END IF;
    IF EXISTS (SELECT 1 FROM movimiento_inventario WHERE id_compra = p_id_compra) THEN
        RAISE EXCEPTION 'La compra % ya fue ingresada al inventario', p_id_compra;
    END IF;

    INSERT INTO movimiento_inventario (id_insumo, id_usuario_solicitante, tipo_movimiento, cantidad, observaciones, id_compra)
    SELECT id_insumo, v_solicitante, 'Entrada', SUM(cantidad), 'Compra #' || p_id_compra, p_id_compra
    FROM detalle_compra
    WHERE id_compra = p_id_compra
    GROUP BY id_insumo;
END;
$$;

-- ---------------------------------------------------------------------
-- 7) Rentabilidad con costo promedio ponderado en bolivianos
-- ---------------------------------------------------------------------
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
        SELECT dc.id_insumo,
               SUM(dc.cantidad * dc.costo_unitario * c.tipo_cambio) / NULLIF(SUM(dc.cantidad), 0) AS costo_prom_bob
        FROM detalle_compra dc
        JOIN compra c ON c.id_compra = dc.id_compra
        GROUP BY dc.id_insumo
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
               SUM(ft.cantidad_estimada * (1 + ft.merma_permitida_porcentaje / 100) * COALESCE(cpi.costo_prom_bob, 0))
                   AS costo_unitario_estimado
        FROM ficha_tecnica ft
        LEFT JOIN costo_promedio_insumo cpi ON ft.id_insumo = cpi.id_insumo
        GROUP BY ft.id_producto
    )
    SELECT
        v.producto_nombre,
        v.unidades,
        v.ingresos,
        ROUND(COALESCE(c.costo_unitario_estimado, 0) * v.unidades, 2),
        ROUND(v.ingresos - COALESCE(c.costo_unitario_estimado, 0) * v.unidades, 2),
        CASE WHEN v.ingresos > 0 THEN
            ROUND(((v.ingresos - COALESCE(c.costo_unitario_estimado, 0) * v.unidades) / v.ingresos * 100)::NUMERIC, 2)
        ELSE 0 END
    FROM ventas v
    LEFT JOIN costos c ON v.id_producto = c.id_producto
    ORDER BY 5 DESC;
END;
$$;
