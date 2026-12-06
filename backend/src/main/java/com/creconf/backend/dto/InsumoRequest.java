package com.creconf.backend.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;

/**
 * Alta de un insumo nuevo. existenciasActuales se inicializa igual a
 * stockInicial; despues de la creacion, las existencias solo cambian
 * via movimientos de inventario (Ciclo 4), nunca editando este campo
 * directamente.
 */
public record InsumoRequest(
        @NotBlank @Size(max = 50) String codigoSku,
        @NotBlank @Size(max = 150) String nombre,
        @NotBlank @Size(max = 50) String categoria,
        @NotBlank @Size(max = 20) String unidadMedida,
        @NotNull @DecimalMin(value = "0.0", inclusive = true) BigDecimal stockInicial,
        @NotNull @DecimalMin(value = "0.0", inclusive = true) BigDecimal stockMinimo,
        String detalles
) {
}
