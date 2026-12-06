package com.creconf.backend.dto;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;

/** Reporte de prendas con falla que hay que rehacer. */
public record ReposicionRequest(
        @NotNull Integer idPedido,
        @NotNull Integer idProducto,
        @NotNull Integer idEmpleadoReporta,
        @NotBlank @Size(max = 50) String areaResponsable,
        @NotBlank @Size(max = 50) String etapaFalla,
        @NotNull @Min(1) Integer cantidad,
        @NotBlank String detalleFallo,
        String fotoEvidenciaUrl,
        @DecimalMin(value = "0.0", inclusive = true) @Digits(integer = 10, fraction = 2) BigDecimal costoEstimado
) {
}
