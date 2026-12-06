-- =====================================================================
-- CRECONF - V28__prospectos_y_control_de_pagos.sql
--
-- 1. PROSPECTOS (flujo que pidio el cliente): una persona llega por
--    primera vez, deja un deposito (anticipo de diseño) y se coordina el
--    diseño. Eso NO es todavia un pedido confirmado. Solo cuando aprueba el
--    diseño y confirma, se vuelve pedido formal (toma su numero PED-…,
--    entra a los reportes y luego a produccion con el 50%).
--    Se guarda en la misma tabla pedido con confirmado = false y numero
--    PRO-AAAA-NNNN, asi el diseño, las muestras y los pagos funcionan igual.
--    Mientras es prospecto: puede no tener prendas ni total, sus pagos son
--    anticipos de diseño sin tope y no cuenta en ventas ni atrasos.
--
-- 2. RASTRO DE PAGOS: quien registro y quien verifico/rechazo cada pago,
--    cuando y por que; cada cambio queda en la bitacora con su autor.
--
-- 3. BITACORA INALTERABLE: no se puede editar ni borrar (solo agregar).
--
-- 4. Precio por debajo del catalogo: motivo en el pedido.
--
-- 5. Verificacion en dos pasos (codigo del celular): columnas en usuario.
--    El secreto se guarda cifrado y nunca entra a la bitacora.
-- =====================================================================

SET LOCAL lock_timeout = '30s';

-- ---------------------------------------------------------------- 1. prospectos
ALTER TABLE pedido ADD COLUMN confirmado BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE pedido ADD COLUMN fecha_confirmacion TIMESTAMPTZ;
ALTER TABLE pedido ADD COLUMN motivo_precio TEXT;
-- Codigo del prospecto (PRO-AAAA-NNNN). Se conserva al confirmar, cuando nro_hoja pasa a PED-…;
-- asi un codigo PRO- nunca se repite.
ALTER TABLE pedido ADD COLUMN nro_prospecto VARCHAR(30) UNIQUE;
UPDATE pedido SET fecha_confirmacion = fecha_ingreso;

-- Un prospecto puede tener anticipos sin total todavia y no tener prendas.
ALTER TABLE pedido DROP CONSTRAINT ck_pedido_anticipo;
ALTER TABLE pedido ADD CONSTRAINT ck_pedido_anticipo
    CHECK (NOT confirmado OR monto_anticipo <= total_pedido);
ALTER TABLE pedido DROP CONSTRAINT pedido_prendas_a_entregar_check;
ALTER TABLE pedido ADD CONSTRAINT ck_pedido_prendas
    CHECK (prendas_a_entregar >= 0 AND (NOT confirmado OR prendas_a_entregar > 0));
-- Un prospecto no pasa de 'Diseño Aprobado' sin confirmarse (o se descarta).
ALTER TABLE pedido ADD CONSTRAINT ck_pedido_prospecto_estado
    CHECK (confirmado OR estado_pedido IN ('Registrado', 'Coordinando Diseño', 'Diseño Aprobado', 'Cancelado'));

CREATE INDEX idx_pedido_prospectos ON pedido (fecha_ingreso) WHERE NOT confirmado;

-- Al confirmar: fecha de confirmacion y estado de pago segun el total nuevo.
CREATE OR REPLACE FUNCTION pedido_confirmacion()
RETURNS TRIGGER AS $$
BEGIN
    IF TG_OP = 'UPDATE' AND OLD.confirmado AND NOT NEW.confirmado THEN
        RAISE EXCEPTION 'Un pedido confirmado no vuelve a ser prospecto (%)', OLD.nro_hoja;
    END IF;
    IF NEW.confirmado AND NEW.fecha_confirmacion IS NULL THEN
        NEW.fecha_confirmacion := CURRENT_TIMESTAMP;
    END IF;
    IF TG_OP = 'UPDATE' THEN
        NEW.estado_pago := (CASE
                WHEN NOT NEW.confirmado                         THEN 'Pendiente'
                WHEN NEW.monto_anticipo >= NEW.total_pedido     THEN 'Pagado Total'
                WHEN NEW.monto_anticipo * 2 >= NEW.total_pedido THEN 'Anticipo 50%'
                ELSE 'Pendiente'
            END)::estado_pago_enum;
    END IF;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_pedido_confirmacion
    BEFORE INSERT OR UPDATE OF confirmado, total_pedido ON pedido
    FOR EACH ROW EXECUTE FUNCTION pedido_confirmacion();

-- Pagos de un prospecto: sin tope de saldo (aun no hay total).
CREATE OR REPLACE FUNCTION validar_pago_saldo()
RETURNS TRIGGER AS $$
DECLARE
    v_saldo_pendiente  DECIMAL(12, 2);
    v_en_verificacion  DECIMAL(12, 2);
    v_estado_pedido    estado_pedido_enum;
    v_confirmado       BOOLEAN;
BEGIN
    SELECT saldo_pendiente, estado_pedido, confirmado
      INTO v_saldo_pendiente, v_estado_pedido, v_confirmado
    FROM pedido
    WHERE id_pedido = NEW.id_pedido
    FOR UPDATE;

    IF NOT FOUND THEN
        RAISE EXCEPTION 'Pedido % no encontrado', NEW.id_pedido;
    END IF;

    IF v_estado_pedido = 'Cancelado' THEN
        RAISE EXCEPTION 'No se pueden registrar pagos en un pedido cancelado (%)', NEW.id_pedido;
    END IF;

    IF NOT v_confirmado THEN
        RETURN NEW;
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
                WHEN NOT p.confirmado                                   THEN 'Pendiente'
                WHEN p.monto_anticipo + v_delta >= p.total_pedido       THEN 'Pagado Total'
                WHEN (p.monto_anticipo + v_delta) * 2 >= p.total_pedido THEN 'Anticipo 50%'
                ELSE 'Pendiente'
            END)::estado_pago_enum
    WHERE p.id_pedido = NEW.id_pedido;

    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

-- Reportes: solo pedidos confirmados (un prospecto aun no es una venta).
CREATE OR REPLACE VIEW vista_pedidos_por_estado AS
SELECT estado_pedido, COUNT(*) AS total
FROM pedido
WHERE confirmado
GROUP BY estado_pedido;

CREATE OR REPLACE VIEW vista_ranking_asesores AS
SELECT e.id_empleado,
       u.nombre AS asesor,
       COUNT(p.id_pedido) AS total_pedidos,
       COALESCE(SUM(p.total_pedido), 0) AS total_vendido
FROM empleado e
JOIN usuario u ON e.id_usuario = u.id_usuario
LEFT JOIN pedido p ON p.id_asesor = e.id_empleado AND p.estado_pedido <> 'Cancelado' AND p.confirmado
WHERE e.area_responsable = 'Ventas' OR e.id_empleado IN (SELECT DISTINCT id_asesor FROM pedido)
GROUP BY e.id_empleado, u.nombre
ORDER BY COALESCE(SUM(p.total_pedido), 0) DESC;

-- La venta cuenta el mes en que se confirmo (no el del primer contacto).
CREATE OR REPLACE FUNCTION reporte_ventas_mensuales(p_anio INT DEFAULT EXTRACT(YEAR FROM CURRENT_DATE)::INT)
RETURNS TABLE (mes VARCHAR, pedidos BIGINT, prendas BIGINT, total_vendido DECIMAL, total_cobrado DECIMAL)
LANGUAGE sql
AS $$
    WITH meses AS (
        SELECT TO_CHAR(make_date(p_anio, m, 1), 'YYYY-MM') AS mes FROM generate_series(1, 12) AS m
    ),
    ventas AS (
        SELECT TO_CHAR(fecha_confirmacion AT TIME ZONE 'America/La_Paz', 'YYYY-MM') AS mes,
               COUNT(*) AS pedidos, SUM(prendas_a_entregar) AS prendas, SUM(total_pedido) AS vendido
        FROM pedido
        WHERE estado_pedido <> 'Cancelado' AND confirmado
          AND EXTRACT(YEAR FROM fecha_confirmacion AT TIME ZONE 'America/La_Paz') = p_anio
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

-- ---------------------------------------------------------------- 2. rastro de pagos
ALTER TABLE pago ADD COLUMN id_usuario_registro INT REFERENCES usuario (id_usuario);
ALTER TABLE pago ADD COLUMN id_usuario_verificacion INT REFERENCES usuario (id_usuario);
ALTER TABLE pago ADD COLUMN fecha_verificacion TIMESTAMPTZ;
ALTER TABLE pago ADD COLUMN motivo_rechazo TEXT;

-- Los pagos viejos en efectivo o ya verificados: la fecha de verificacion es la del pago.
UPDATE pago SET fecha_verificacion = fecha_pago WHERE estado_confirmacion <> 'Pendiente';

CREATE OR REPLACE FUNCTION bitacora_pago()
RETURNS TRIGGER AS $$
BEGIN
    INSERT INTO bitacora (id_usuario, tabla_afectada, registro_afectado, accion, datos_anteriores, datos_nuevos)
    VALUES (CASE WHEN TG_OP = 'INSERT' THEN NEW.id_usuario_registro
                 ELSE COALESCE(NEW.id_usuario_verificacion, NEW.id_usuario_registro) END,
            'pago', NEW.id_pago, TG_OP,
            CASE WHEN TG_OP = 'UPDATE' THEN to_jsonb(OLD) END,
            to_jsonb(NEW));
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_bitacora_pago
    AFTER INSERT OR UPDATE ON pago
    FOR EACH ROW EXECUTE FUNCTION bitacora_pago();

-- ---------------------------------------------------------------- 3. bitacora inalterable
-- Solo se agrega. Unica excepcion: cuando se elimina un usuario sin historial,
-- la llave foranea pone id_usuario en NULL (ON DELETE SET NULL) y nada mas cambia.
CREATE OR REPLACE FUNCTION bitacora_inalterable()
RETURNS TRIGGER AS $$
BEGIN
    IF TG_OP = 'UPDATE'
       AND OLD.id_usuario IS NOT NULL AND NEW.id_usuario IS NULL
       AND (to_jsonb(NEW) - 'id_usuario') = (to_jsonb(OLD) - 'id_usuario') THEN
        RETURN NEW;
    END IF;
    RAISE EXCEPTION 'La bitácora no se puede modificar ni borrar';
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_bitacora_inalterable
    BEFORE UPDATE OR DELETE ON bitacora
    FOR EACH ROW EXECUTE FUNCTION bitacora_inalterable();

CREATE TRIGGER trg_bitacora_sin_vaciar
    BEFORE TRUNCATE ON bitacora
    FOR EACH STATEMENT EXECUTE FUNCTION bitacora_inalterable();

-- ---------------------------------------------------------------- 5. verificacion en dos pasos
ALTER TABLE usuario ADD COLUMN mfa_activo BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE usuario ADD COLUMN mfa_secreto TEXT;          -- cifrado (AES-GCM), nunca en texto plano
ALTER TABLE usuario ADD COLUMN mfa_ultimo_paso BIGINT;    -- ultimo codigo usado: no se acepta dos veces

-- La bitacora de usuario ignora el secreto y el ultimo codigo (se registra aparte
-- "activó / desactivó la verificación en dos pasos").
DROP TRIGGER IF EXISTS trg_bitacora_usuario ON usuario;
DROP TRIGGER IF EXISTS trg_bitacora_usuario_cambio ON usuario;

CREATE TRIGGER trg_bitacora_usuario
    AFTER INSERT OR DELETE ON usuario
    FOR EACH ROW EXECUTE FUNCTION registrar_bitacora(
        'id_usuario', 'password', 'intentos_fallidos', 'bloqueado_hasta', 'ultimo_acceso', 'tema_preferido',
        'mfa_secreto', 'mfa_ultimo_paso');

CREATE TRIGGER trg_bitacora_usuario_cambio
    AFTER UPDATE ON usuario
    FOR EACH ROW
    WHEN ((to_jsonb(OLD) - ARRAY['intentos_fallidos', 'bloqueado_hasta', 'ultimo_acceso', 'tema_preferido',
                                 'mfa_secreto', 'mfa_ultimo_paso'])
          IS DISTINCT FROM
          (to_jsonb(NEW) - ARRAY['intentos_fallidos', 'bloqueado_hasta', 'ultimo_acceso', 'tema_preferido',
                                 'mfa_secreto', 'mfa_ultimo_paso']))
    EXECUTE FUNCTION registrar_bitacora(
        'id_usuario', 'password', 'intentos_fallidos', 'bloqueado_hasta', 'ultimo_acceso', 'tema_preferido',
        'mfa_secreto', 'mfa_ultimo_paso');
