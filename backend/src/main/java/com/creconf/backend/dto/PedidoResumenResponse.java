package com.creconf.backend.dto;

import com.creconf.backend.entity.EstadoPago;
import com.creconf.backend.entity.EstadoPedido;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

/**
 * Version liviana del pedido para grillas y listados (sin detalles).
 * atrasado = la fecha de entrega ya paso y el pedido no esta cerrado.
 */
public record PedidoResumenResponse(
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
        EstadoPago estadoPago,
        EstadoPedido estadoPedido,
        Integer prendasAEntregar,
        boolean atrasado,
        /* V28 */
        boolean confirmado
) {
}
