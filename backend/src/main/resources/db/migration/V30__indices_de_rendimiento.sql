-- =====================================================================
-- CRECONF - V30__indices_de_rendimiento.sql
--
-- Rendimiento para cuando crezcan los datos (empresa grande). Medido con
-- 20 mil pedidos: cada llave foranea sin indice obliga a recorrer la tabla
-- entera al buscar, unir o borrar. Se agrega un indice a TODAS las llaves
-- foraneas que no tenian (44) y uno compuesto para la consulta mas usada
-- (pedidos de un estado, del mas reciente al mas antiguo).
-- =====================================================================

SET LOCAL lock_timeout = '30s';

CREATE INDEX IF NOT EXISTS idx_pedido_estado_ingreso ON pedido (estado_pedido, fecha_ingreso DESC);

CREATE INDEX IF NOT EXISTS idx_fk_archivo_subido_por ON archivo (subido_por);
CREATE INDEX IF NOT EXISTS idx_fk_bajada_atc_id_empleado_recibe ON bajada_atc (id_empleado_recibe);
CREATE INDEX IF NOT EXISTS idx_fk_bajada_atc_id_usuario_entrega ON bajada_atc (id_usuario_entrega);
CREATE INDEX IF NOT EXISTS idx_fk_cliente_alianza_asignada_por ON cliente (alianza_asignada_por);
CREATE INDEX IF NOT EXISTS idx_fk_cliente_id_alianza ON cliente (id_alianza);
CREATE INDEX IF NOT EXISTS idx_fk_cliente_registrado_por ON cliente (registrado_por);
CREATE INDEX IF NOT EXISTS idx_fk_compra_registrado_por ON compra (registrado_por);
CREATE INDEX IF NOT EXISTS idx_fk_cotizacion_alianza_aplicada_por ON cotizacion (alianza_aplicada_por);
CREATE INDEX IF NOT EXISTS idx_fk_cotizacion_detalle_id_cotizacion ON cotizacion_detalle (id_cotizacion);
CREATE INDEX IF NOT EXISTS idx_fk_cotizacion_detalle_id_variante ON cotizacion_detalle (id_variante);
CREATE INDEX IF NOT EXISTS idx_fk_cotizacion_id_alianza ON cotizacion (id_alianza);
CREATE INDEX IF NOT EXISTS idx_fk_cotizacion_promocion_id_promocion ON cotizacion_promocion (id_promocion);
CREATE INDEX IF NOT EXISTS idx_fk_despacho_agenda_id_usuario_entrega ON despacho_agenda (id_usuario_entrega);
CREATE INDEX IF NOT EXISTS idx_fk_despacho_agenda_id_usuario_registra ON despacho_agenda (id_usuario_registra);
CREATE INDEX IF NOT EXISTS idx_fk_diseno_id_archivo_muestra ON diseno (id_archivo_muestra);
CREATE INDEX IF NOT EXISTS idx_fk_diseno_muestra_id_archivo ON diseno_muestra (id_archivo);
CREATE INDEX IF NOT EXISTS idx_fk_diseno_muestra_subida_por ON diseno_muestra (subida_por);
CREATE INDEX IF NOT EXISTS idx_fk_diseno_pauta_imagen_id_archivo ON diseno_pauta_imagen (id_archivo);
CREATE INDEX IF NOT EXISTS idx_fk_diseno_pauta_imagen_subida_por ON diseno_pauta_imagen (subida_por);
CREATE INDEX IF NOT EXISTS idx_fk_lista_confirmada_detalle_id_tipo_prenda ON lista_confirmada_detalle (id_tipo_prenda);
CREATE INDEX IF NOT EXISTS idx_fk_lista_confirmada_id_archivo_respaldo ON lista_confirmada (id_archivo_respaldo);
CREATE INDEX IF NOT EXISTS idx_fk_lista_confirmada_id_coordinador ON lista_confirmada (id_coordinador);
CREATE INDEX IF NOT EXISTS idx_fk_movimiento_inventario_id_usuario_solicitante ON movimiento_inventario (id_usuario_solicitante);
CREATE INDEX IF NOT EXISTS idx_fk_movimiento_strivo_id_usuario ON movimiento_strivo (id_usuario);
CREATE INDEX IF NOT EXISTS idx_fk_movimiento_strivo_id_venta ON movimiento_strivo (id_venta);
CREATE INDEX IF NOT EXISTS idx_fk_pago_id_archivo_comprobante ON pago (id_archivo_comprobante);
CREATE INDEX IF NOT EXISTS idx_fk_pago_id_usuario_registro ON pago (id_usuario_registro);
CREATE INDEX IF NOT EXISTS idx_fk_pago_id_usuario_verificacion ON pago (id_usuario_verificacion);
CREATE INDEX IF NOT EXISTS idx_fk_pedido_area_id_usuario_entrada ON pedido_area (id_usuario_entrada);
CREATE INDEX IF NOT EXISTS idx_fk_pedido_area_id_usuario_salida ON pedido_area (id_usuario_salida);
CREATE INDEX IF NOT EXISTS idx_fk_promocion_creada_por ON promocion (creada_por);
CREATE INDEX IF NOT EXISTS idx_fk_reposicion_id_empleado_reporta ON reposicion (id_empleado_reporta);
CREATE INDEX IF NOT EXISTS idx_fk_reposicion_id_producto ON reposicion (id_producto);
CREATE INDEX IF NOT EXISTS idx_fk_salida_taller_id_asesor ON salida_taller (id_asesor);
CREATE INDEX IF NOT EXISTS idx_fk_salida_taller_id_empleado_recibe ON salida_taller (id_empleado_recibe);
CREATE INDEX IF NOT EXISTS idx_fk_salida_taller_id_encargado ON salida_taller (id_encargado);
CREATE INDEX IF NOT EXISTS idx_fk_salida_taller_id_usuario_registra ON salida_taller (id_usuario_registra);
CREATE INDEX IF NOT EXISTS idx_fk_stock_producto_id_pedido_origen ON stock_producto (id_pedido_origen);
CREATE INDEX IF NOT EXISTS idx_fk_usuario_id_rol ON usuario (id_rol);
CREATE INDEX IF NOT EXISTS idx_fk_venta_strivo_detalle_id_variante ON venta_strivo_detalle (id_variante);
CREATE INDEX IF NOT EXISTS idx_fk_venta_strivo_detalle_id_venta ON venta_strivo_detalle (id_venta);
CREATE INDEX IF NOT EXISTS idx_fk_venta_strivo_id_archivo_comprobante ON venta_strivo (id_archivo_comprobante);
CREATE INDEX IF NOT EXISTS idx_fk_venta_strivo_id_cliente ON venta_strivo (id_cliente);
CREATE INDEX IF NOT EXISTS idx_fk_venta_strivo_id_vendedor ON venta_strivo (id_vendedor);
