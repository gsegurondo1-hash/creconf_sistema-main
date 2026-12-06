package com.creconf.backend.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record InsumoResponse(
        Integer idInsumo,
        String codigoSku,
        String nombre,
        String categoria,
        String unidadMedida,
        BigDecimal existenciasActuales,
        BigDecimal stockMinimo,
        boolean stockBajo,
        OffsetDateTime ultimaActualizacion
) {
}
