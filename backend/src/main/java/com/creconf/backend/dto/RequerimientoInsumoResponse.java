package com.creconf.backend.dto;

import java.math.BigDecimal;

/**
 * Cuanto se necesita de un insumo frente a lo que hay.
 * faltante = max(0, requerido - disponible)
 * sugerenciaCompra = max(0, requerido + stockMinimo - disponible): comprar
 * lo que falta y ademas reponer el colchon minimo.
 */
public record RequerimientoInsumoResponse(
        Integer idInsumo,
        String codigoSku,
        String nombre,
        String unidadMedida,
        BigDecimal requerido,
        BigDecimal disponible,
        BigDecimal faltante,
        BigDecimal stockMinimo,
        BigDecimal sugerenciaCompra
) {
}
