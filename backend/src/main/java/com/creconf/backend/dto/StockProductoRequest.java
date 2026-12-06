package com.creconf.backend.dto;

import com.creconf.backend.entity.TipoAlmacen;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;

/**
 * Ingreso de prendas terminadas al almacen. Un SOBRANTE_PRODUCCION debe
 * indicar de que pedido salio (idPedidoOrigen) y se cuenta a mano: ya no
 * se inventa un porcentaje automatico.
 */
public record StockProductoRequest(
        @NotNull Integer idProducto,
        Integer idPedidoOrigen,
        @NotNull TipoAlmacen tipoAlmacen,
        @NotNull @Min(1) Integer cantidad,
        boolean estaPersonalizado,
        @DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal precioRemate,
        @Size(max = 100) String ubicacionAlmacen,
        String motivoIngreso
) {
}
