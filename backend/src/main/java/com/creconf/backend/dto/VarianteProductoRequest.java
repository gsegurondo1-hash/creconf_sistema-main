package com.creconf.backend.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;

public record VarianteProductoRequest(
        @NotNull Integer idProducto,
        @NotBlank @Size(max = 10) String talla,
        @NotBlank @Size(max = 50) String colorBase,
        /** V19: ajuste fijo en Bs para esta talla/color; puede ser negativo (tallas de niño) */
        @NotNull BigDecimal sobreprecio
) {
}
