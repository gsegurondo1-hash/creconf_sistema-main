-- =====================================================================
-- CRECONF - V4__datos_iniciales.sql
-- =====================================================================

INSERT INTO rol (nombre, descripcion) VALUES
    ('Administrador', 'Acceso total al sistema y al panel gerencial'),
    ('Asesor',        'Gestión de clientes, cotizaciones, pedidos y pagos'),
    ('Diseñador',     'Gestión del ciclo de diseño de los pedidos asignados'),
    ('Producción',    'Seguimiento y actualización de las etapas de producción'),
    ('Almacén',       'Gestión de inventario, insumos, compras y despachos'),
    ('Cliente',       'Portal de autoservicio: consulta de sus propios pedidos');

-- Password en texto plano: Creconf2026*  (CAMBIALA apenas entres)
INSERT INTO usuario (id_rol, nombre, telefono, email, password, direccion)
VALUES (
    (SELECT id_rol FROM rol WHERE nombre = 'Administrador'),
    'Juan José Montaño Méndez',
    '591-70000000',
    'admin@creconf.com',
    crypt('Creconf2026*', gen_salt('bf')),
    'Entre 4to y 5to anillo, Av. Virgen de Cotoca, Santa Cruz de la Sierra'
);

INSERT INTO empleado (id_usuario, tipo_contrato, area_responsable)
VALUES (
    (SELECT id_usuario FROM usuario WHERE email = 'admin@creconf.com'),
    'Indefinido',
    'Gerencia'
);
