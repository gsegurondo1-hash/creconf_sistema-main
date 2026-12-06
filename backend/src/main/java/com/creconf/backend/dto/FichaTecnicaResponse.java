package com.creconf.backend.dto;

import java.math.BigDecimal;

public record FichaTecnicaResponse(
        Integer idFichaTecnica,
        Integer idProducto,
        String nombreProducto,
        Integer idInsumo,
        String codigoSku,
        String nombreInsumo,
        String unidadMedida,
        BigDecimal cantidadEstimada,
        BigDecimal mermaPermitidaPorcentaje,
        BigDecimal cantidadConMerma,
        String observaciones
) {
}
