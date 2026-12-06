package com.creconf.backend.dto;

import com.creconf.backend.entity.EtapaProduccion;
import jakarta.validation.constraints.NotNull;

public record IniciarEtapaRequest(
        @NotNull Integer idPedido,
        @NotNull EtapaProduccion etapa,
        @NotNull Integer idResponsable,
        String observaciones
) {
}
