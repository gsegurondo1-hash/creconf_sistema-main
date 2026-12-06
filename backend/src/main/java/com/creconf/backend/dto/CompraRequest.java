package com.creconf.backend.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.util.List;

/**
 * Compra de insumos. Al registrarla, los insumos entran al inventario en
 * la misma operacion (no hay paso manual que se pueda olvidar o repetir).
 * moneda: BOB (por defecto) o USD; en USD el tipo de cambio es obligatorio.
 * El total NO se recibe: lo calcula la BD desde las lineas.
 */
public record CompraRequest(
        @NotNull Integer idProveedor,
        @NotNull Integer idUsuarioRegistra,
        @Pattern(regexp = "BOB|USD", message = "Moneda: BOB o USD") String moneda,
        @DecimalMin(value = "0.0001") @Digits(integer = 4, fraction = 4) BigDecimal tipoCambio,
        @Size(max = 50) String referenciaFactura,
        @NotEmpty @Valid List<DetalleCompraRequest> detalles
) {
}
