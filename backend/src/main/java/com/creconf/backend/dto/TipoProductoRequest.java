package com.creconf.backend.dto;

import com.creconf.backend.entity.DificultadProduccion;
import jakarta.validation.constraints.*;

public record TipoProductoRequest(
        @NotBlank @Size(max = 100) String nombre,
        String descripcion,
        @NotNull DificultadProduccion dificultadProduccion,
        @NotNull @Min(0) Integer tiempoProduccionHoras
) {
}
