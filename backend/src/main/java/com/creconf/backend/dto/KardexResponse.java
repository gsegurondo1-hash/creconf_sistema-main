package com.creconf.backend.dto;

import java.math.BigDecimal;
import java.util.List;

/** Tarjeta de existencias de un insumo: movimientos con su saldo, del mas nuevo al mas viejo. */
public record KardexResponse(
        Integer idInsumo,
        String codigoSku,
        String nombre,
        String unidadMedida,
        BigDecimal existenciasActuales,
        BigDecimal stockMinimo,
        List<MovimientoResponse> movimientos
) {
}
