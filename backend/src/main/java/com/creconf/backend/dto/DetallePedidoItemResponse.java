package com.creconf.backend.dto;

public record DetallePedidoItemResponse(
        Integer idItem,
        Integer numeroDorsal,
        String nombrePersonalizado,
        String observacion
) {
}
