package com.creconf.backend.dto;

import com.creconf.backend.entity.EstadoPago;
import com.creconf.backend.entity.EstadoPedido;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/** Pedido completo, con sus lineas y personalizaciones. */
public record PedidoResponse(
        Integer idPedido,
        String nroHoja,
        Integer idCliente,
        String nombreCliente,
        Integer idAsesor,
        String nombreAsesor,
        String linea,
        OffsetDateTime fechaIngreso,
        LocalDate fechaEntregaEstimada,
        BigDecimal totalPedido,
        BigDecimal montoAnticipo,
        BigDecimal saldoPendiente,
        BigDecimal porcentajePagado,
        String moneda,
        EstadoPago estadoPago,
        EstadoPedido estadoPedido,
        OffsetDateTime fechaUltimoEstado,
        Integer prendasAEntregar,
        String observaciones,
        boolean atrasado,
        List<DetallePedidoResponse> detalles,
        /* V28 */
        boolean confirmado,
        OffsetDateTime fechaConfirmacion,
        String motivoPrecio,
        String nroProspecto
) {
    /** Prospecto = primer contacto con anticipo de diseño, aun no es un pedido confirmado. */
    public boolean esProspecto() {
        return !confirmado;
    }
}
