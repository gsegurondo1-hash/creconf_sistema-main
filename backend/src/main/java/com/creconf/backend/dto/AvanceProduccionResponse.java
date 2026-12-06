package com.creconf.backend.dto;

import com.creconf.backend.entity.EstadoPedido;
import com.creconf.backend.entity.EtapaProduccion;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Foto del avance de un pedido en el taller.
 * etapaEnCurso: la etapa abierta ahora (null si no hay ninguna abierta).
 * siguienteEtapa: la proxima que se puede iniciar (null si no corresponde).
 */
public record AvanceProduccionResponse(
        Integer idPedido,
        String nroHoja,
        String nombreCliente,
        EstadoPedido estadoPedido,
        LocalDate fechaEntregaEstimada,
        int etapasCompletadas,
        int totalEtapas,
        BigDecimal porcentajeAvance,
        EtapaProduccion etapaEnCurso,
        EtapaProduccion siguienteEtapa,
        BigDecimal horasAcumuladas,
        long reposicionesAbiertas,
        List<EtapaResponse> etapas
) {
}
