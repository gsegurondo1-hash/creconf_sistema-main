package com.creconf.backend.dto;

import com.creconf.backend.entity.EstadoFactura;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record FacturaResponse(
        Integer idFactura,
        Integer idPedido,
        String nroHoja,
        String nroFactura,
        String cuf,
        String nitRazonSocial,
        BigDecimal montoTotal,
        String moneda,
        OffsetDateTime fechaEmision,
        EstadoFactura estado,
        String motivoAnulacion,
        OffsetDateTime fechaAnulacion,
        String descripcion
) {
}
