package com.creconf.backend.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.util.List;

/**
 * Proforma: usa las MISMAS lineas que un pedido (variante, cantidad y, opcionalmente, precio
 * negociado), asi se cotiza igual que se vende. V20: tipo (Personalizado | STRIVO) y las
 * promociones vigentes que se le aplican (opcional). La alianza del cliente se aplica sola.
 */
public record CotizacionRequest(
        @NotNull Integer idCliente,
        @NotNull Integer idAsesor,
        @NotEmpty @Valid List<DetallePedidoRequest> lineas,
        @NotBlank @Pattern(regexp = "Personalizado|STRIVO", message = "La proforma es Personalizado o STRIVO") String tipo,
        List<Integer> idsPromociones
) {
}
