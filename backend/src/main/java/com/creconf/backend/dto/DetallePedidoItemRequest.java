package com.creconf.backend.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

/** Personalizacion de UNA prenda (dorsal y/o nombre estampado). Todo opcional. */
public record DetallePedidoItemRequest(
        @Min(0) Integer numeroDorsal,
        @Size(max = 100) String nombrePersonalizado,
        String observacion
) {
}
