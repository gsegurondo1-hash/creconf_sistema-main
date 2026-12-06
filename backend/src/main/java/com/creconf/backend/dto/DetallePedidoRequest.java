package com.creconf.backend.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.List;

/**
 * Una linea del pedido.
 *
 * precioUnitario es OPCIONAL: si viene null se usa el precio de catalogo
 * (precio_base del producto + sobreprecio de la variante). Si el asesor
 * negocio otro precio, lo manda explicito.
 *
 * items (personalizacion por prenda) es opcional; si viene, no puede
 * tener mas elementos que la cantidad.
 */
public record DetallePedidoRequest(
        @NotNull Integer idVariante,
        @NotNull @Min(1) Integer cantidad,
        @DecimalMin(value = "0.0", inclusive = true) BigDecimal precioUnitario,
        @Valid List<DetallePedidoItemRequest> items
) {
}
