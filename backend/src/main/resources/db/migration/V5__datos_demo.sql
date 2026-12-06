-- =====================================================================
-- CRECONF - V5__datos_demo.sql (OPCIONAL)
-- =====================================================================

INSERT INTO usuario (id_rol, nombre, telefono, email, password) VALUES
    ((SELECT id_rol FROM rol WHERE nombre = 'Asesor'),     'Roger Vargas',   '591-71111111', 'roger@creconf.com',   crypt('Creconf2026*', gen_salt('bf'))),
    ((SELECT id_rol FROM rol WHERE nombre = 'Asesor'),     'Junior Aguilar', '591-72222222', 'junior@creconf.com',  crypt('Creconf2026*', gen_salt('bf'))),
    ((SELECT id_rol FROM rol WHERE nombre = 'Asesor'),     'Andrés Rojas',   '591-73333333', 'andres@creconf.com',  crypt('Creconf2026*', gen_salt('bf'))),
    ((SELECT id_rol FROM rol WHERE nombre = 'Diseñador'),  'Luis Fernández', '591-74444444', 'luis@creconf.com',    crypt('Creconf2026*', gen_salt('bf'))),
    ((SELECT id_rol FROM rol WHERE nombre = 'Diseñador'),  'Douglas Peña',   '591-75555555', 'douglas@creconf.com', crypt('Creconf2026*', gen_salt('bf'))),
    ((SELECT id_rol FROM rol WHERE nombre = 'Producción'), 'Marco Suárez',   '591-76666666', 'marco@creconf.com',   crypt('Creconf2026*', gen_salt('bf'))),
    ((SELECT id_rol FROM rol WHERE nombre = 'Almacén'),    'Patricia Ibáñez','591-77777777', 'patricia@creconf.com',crypt('Creconf2026*', gen_salt('bf'))),
    ((SELECT id_rol FROM rol WHERE nombre = 'Cliente'),    'Carlos Medina',  '591-78888888', 'carlos.medina@gmail.com', crypt('Creconf2026*', gen_salt('bf')));

INSERT INTO empleado (id_usuario, tipo_contrato, area_responsable)
SELECT id_usuario, 'Indefinido',
       CASE
           WHEN email LIKE 'roger%' OR email LIKE 'junior%' OR email LIKE 'andres%' THEN 'Ventas'
           WHEN email LIKE 'luis%' OR email LIKE 'douglas%' THEN 'Diseño'
           WHEN email LIKE 'marco%' THEN 'Producción'
           WHEN email LIKE 'patricia%' THEN 'Almacén'
       END
FROM usuario
WHERE email IN ('roger@creconf.com','junior@creconf.com','andres@creconf.com',
                 'luis@creconf.com','douglas@creconf.com','marco@creconf.com','patricia@creconf.com');

INSERT INTO cliente (id_usuario, nombre, telefono, nro_documento, ciudad)
SELECT id_usuario, 'Carlos Medina', '591-78888888', '9876543', 'Santa Cruz de la Sierra'
FROM usuario WHERE email = 'carlos.medina@gmail.com';

INSERT INTO usuario (id_rol, nombre, telefono, email, password) VALUES
    ((SELECT id_rol FROM rol WHERE nombre = 'Cliente'), 'Club Deportivo Oriente', '591-79999999', 'club.oriente@gmail.com', crypt('Creconf2026*', gen_salt('bf')));

INSERT INTO cliente (id_usuario, nombre, telefono, nro_documento, ciudad)
SELECT id_usuario, 'Club Deportivo Oriente', '591-79999999', '1234567890123', 'Santa Cruz de la Sierra'
FROM usuario WHERE email = 'club.oriente@gmail.com';

INSERT INTO tipo_producto (nombre, descripcion, dificultad_produccion, tiempo_produccion_horas) VALUES
    ('Polera',  'Polera deportiva de uniforme', 'Media', 4),
    ('Short',   'Short deportivo a juego',      'Baja',  2),
    ('Buzo',    'Buzo deportivo completo',      'Alta',  8),
    ('Gorra',   'Gorra con bordado o estampado','Baja',  1);

INSERT INTO producto (id_tipo_producto, nombre, linea, descripcion, precio_base) VALUES
    ((SELECT id_tipo_producto FROM tipo_producto WHERE nombre = 'Polera'), 'Polera Estándar',  'Estándar', 'Polera de uniforme, tela básica',              90.00),
    ((SELECT id_tipo_producto FROM tipo_producto WHERE nombre = 'Polera'), 'Polera Premium',   'Premium',  'Polera de uniforme, tela dry-fit',             130.00),
    ((SELECT id_tipo_producto FROM tipo_producto WHERE nombre = 'Polera'), 'Polera Élite',     'Élite',    'Polera de uniforme, tela importada, sublimado full', 180.00),
    ((SELECT id_tipo_producto FROM tipo_producto WHERE nombre = 'Short'),  'Short Estándar',   'Estándar', 'Short a juego con la polera',                  60.00),
    ((SELECT id_tipo_producto FROM tipo_producto WHERE nombre = 'Buzo'),   'Buzo Premium',     'Premium',  'Buzo completo para entrenamiento',             250.00);

INSERT INTO variante_producto (id_producto, talla, color_base, sobreprecio)
SELECT p.id_producto, talla, 'Azul/Blanco', 0.00
FROM producto p, (VALUES ('S'),('M'),('L'),('XL')) AS t(talla)
WHERE p.nombre IN ('Polera Estándar', 'Polera Premium', 'Polera Élite', 'Short Estándar', 'Buzo Premium');

INSERT INTO proveedor (nombre, contacto, telefono, email) VALUES
    ('Textiles Bolivia SRL', 'Juan Pérez',  '591-71234567', 'ventas@textilesbolivia.com'),
    ('Tela Premium SA',      'María López', '591-72345678', 'info@telapremium.com');

INSERT INTO insumo (codigo_sku, nombre, categoria, unidad_medida, stock_inicial, existencias_actuales, stock_minimo) VALUES
    ('SKU-TEL-001', 'Tela Dry-Fit Azul',   'Tela',      'Metros',   200.00, 180.00, 20.00),
    ('SKU-TEL-002', 'Tela Algodón Blanco', 'Tela',      'Metros',   150.00,  12.00, 15.00),
    ('SKU-HIL-001', 'Hilo Poliéster',      'Insumo',    'Conos',     80.00,  60.00,  8.00),
    ('SKU-TIN-001', 'Tinta Sublimación',   'Insumo',    'Litros',    40.00,   0.00,  5.00);

INSERT INTO ficha_tecnica (id_producto, id_insumo, cantidad_estimada, merma_permitida_porcentaje) VALUES
    ((SELECT id_producto FROM producto WHERE nombre = 'Polera Estándar'), (SELECT id_insumo FROM insumo WHERE codigo_sku = 'SKU-TEL-002'), 0.60, 5.00),
    ((SELECT id_producto FROM producto WHERE nombre = 'Polera Premium'),  (SELECT id_insumo FROM insumo WHERE codigo_sku = 'SKU-TEL-001'), 0.65, 5.00),
    ((SELECT id_producto FROM producto WHERE nombre = 'Polera Élite'),    (SELECT id_insumo FROM insumo WHERE codigo_sku = 'SKU-TIN-001'), 0.10, 2.00);

DO $$
DECLARE
    v_id_cliente   INT;
    v_id_asesor    INT;
    v_id_variante  INT;
    v_id_pedido    INT;
    v_id_disenador INT;
    v_id_empleado  INT;
    v_id_usuario   INT;
    v_etapa        etapa_produccion_enum;
BEGIN
    SELECT id_cliente INTO v_id_cliente FROM cliente WHERE nombre = 'Club Deportivo Oriente';
    SELECT e.id_empleado INTO v_id_asesor FROM empleado e JOIN usuario u ON e.id_usuario = u.id_usuario WHERE u.email = 'roger@creconf.com';
    SELECT vp.id_variante INTO v_id_variante FROM variante_producto vp JOIN producto p ON vp.id_producto = p.id_producto WHERE p.nombre = 'Polera Premium' AND vp.talla = 'M';

    CALL registrar_pedido(
        'PED-2026-0001', v_id_cliente, v_id_asesor, 'Premium',
        (CURRENT_DATE + INTERVAL '20 days')::DATE,
        50 * 130.00, 50 * 130.00 * 0.5, 50,
        'Uniforme de local, logo del club en el pecho',
        jsonb_build_array(jsonb_build_object('id_variante', v_id_variante, 'cantidad', 50, 'precio_unitario', 130.00))
    );

    SELECT id_pedido INTO v_id_pedido FROM pedido WHERE nro_hoja = 'PED-2026-0001';

    CALL procesar_pago(v_id_pedido, 3250.00, 'Anticipo', 'QR');

    SELECT e.id_empleado INTO v_id_disenador FROM empleado e JOIN usuario u ON e.id_usuario = u.id_usuario WHERE u.email = 'luis@creconf.com';

    INSERT INTO diseno (nro_diseno, id_pedido, id_disenador, estado_diseno)
    VALUES ('DIS-2026-0001', v_id_pedido, v_id_disenador, 'En Proceso');

    UPDATE diseno SET estado_diseno = 'Aprobado' WHERE nro_diseno = 'DIS-2026-0001';

    SELECT e.id_empleado INTO v_id_empleado FROM empleado e JOIN usuario u ON e.id_usuario = u.id_usuario WHERE u.email = 'marco@creconf.com';

    FOREACH v_etapa IN ARRAY ARRAY['Corte','Impresión','Confección','Plancha','Terminado']::etapa_produccion_enum[]
    LOOP
        CALL actualizar_estado_produccion(v_id_pedido, v_etapa, v_id_empleado, 'En Proceso');
        CALL actualizar_estado_produccion(v_id_pedido, v_etapa, v_id_empleado, 'Completado');
    END LOOP;

    SELECT id_usuario INTO v_id_usuario FROM usuario WHERE email = 'patricia@creconf.com';

    CALL registrar_despacho(
        v_id_pedido, 'Delivery Local', v_id_usuario,
        'Santa Cruz de la Sierra', 'Av. San Martín 789',
        CURRENT_TIMESTAMP + INTERVAL '2 days'
    );
END $$;
