package com.creconf.backend.dto;

import com.creconf.backend.entity.EstadoEtapa;
import com.creconf.backend.entity.EstadoPedido;
import com.creconf.backend.entity.EtapaProduccion;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/** Una etapa registrada + como quedo el pedido (para ver si paso a 'Listo para Despacho'). */
public record EtapaResponse(
        Integer idSeguimiento,
        Integer idPedido,
        String nroHoja,
        EtapaProduccion etapa,
        EstadoEtapa estadoEtapa,
        Integer idResponsable,
        String nombreResponsable,
        OffsetDateTime fechaInicio,
        OffsetDateTime fechaFin,
        BigDecimal horasReales,
        String observaciones,
        EstadoPedido estadoPedido
) {
}
