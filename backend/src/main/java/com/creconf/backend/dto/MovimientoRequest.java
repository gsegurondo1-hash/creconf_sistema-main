package com.creconf.backend.dto;

import com.creconf.backend.entity.TipoMovimiento;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;

/**
 * Ajuste MANUAL de inventario (merma, conteo fisico, devolucion...). Las
 * entradas por compra y las salidas por produccion se generan solas; esto
 * es para lo demas, y por eso exige explicar el motivo.
 */
public record MovimientoRequest(
        @NotNull Integer idInsumo,
        @NotNull Integer idUsuario,
        @NotNull TipoMovimiento tipo,
        @NotNull @DecimalMin("0.01") @Digits(integer = 10, fraction = 2) BigDecimal cantidad,
        @NotBlank(message = "Explica el motivo del ajuste") String observaciones
) {
}
