package com.creconf.backend.dto;

import com.creconf.backend.entity.EstadoConfirmacionPago;
import com.creconf.backend.entity.EstadoPago;
import com.creconf.backend.entity.TipoPago;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * Pago registrado + como quedo el pedido despues de aplicarlo
 * (saldoPendientePedido / estadoPagoPedido), para que la pantalla lo
 * muestre sin volver a consultar el pedido.
 * V18: tipo de pago, % del total, detalle e id de la imagen del comprobante (null si no hay).
 */
public record PagoResponse(
        Integer idPago,
        Integer idPedido,
        String nroHoja,
        BigDecimal montoPagado,
        String moneda,
        TipoPago tipoPago,
        BigDecimal porcentajeDelTotal,
        String metodoPago,
        String comprobanteUrl,
        Integer idArchivoComprobante,
        String nroComprobanteQr,
        String detalle,
        EstadoConfirmacionPago estadoConfirmacion,
        OffsetDateTime fechaPago,
        BigDecimal saldoPendientePedido,
        EstadoPago estadoPagoPedido,
        /* V28: rastro del pago */
        String registradoPor,
        String verificadoPor,
        OffsetDateTime fechaVerificacion,
        String motivoRechazo,
        boolean deProspecto
) {
    public boolean tieneComprobante() {
        return idArchivoComprobante != null;
    }
}
