package com.creconf.backend.dto;

import jakarta.validation.constraints.NotNull;

/** Asigna (o reasigna) el diseñador de un pedido. */
public record AsignarDisenoRequest(
        @NotNull Integer idPedido,
        @NotNull Integer idDisenador
) {
}
