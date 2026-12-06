package com.creconf.backend.dto;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;

/** Cuanto de un insumo lleva UNA prenda del producto. Si ya existia, se actualiza. */
public record FichaTecnicaRequest(
        @NotNull Integer idProducto,
        @NotNull Integer idInsumo,
        @NotNull @DecimalMin("0.0001") @Digits(integer = 6, fraction = 4) BigDecimal cantidadEstimada,
        @DecimalMin("0.00") @DecimalMax("100.00") BigDecimal mermaPermitidaPorcentaje,
        String observaciones
) {
}
