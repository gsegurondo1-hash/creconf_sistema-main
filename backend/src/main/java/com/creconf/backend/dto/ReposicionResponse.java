package com.creconf.backend.dto;

import com.creconf.backend.entity.EstadoReposicion;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record ReposicionResponse(
        Integer idReposicion,
        Integer idPedido,
        String nroHoja,
        Integer idProducto,
        String nombreProducto,
        Integer idEmpleadoReporta,
        String nombreEmpleadoReporta,
        String areaResponsable,
        String etapaFalla,
        Integer cantidad,
        String detalleFallo,
        String fotoEvidenciaUrl,
        BigDecimal costoEstimado,
        String moneda,
        EstadoReposicion estado,
        OffsetDateTime fechaReporte
) {
}
