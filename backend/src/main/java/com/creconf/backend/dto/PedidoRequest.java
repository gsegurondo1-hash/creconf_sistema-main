package com.creconf.backend.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.time.LocalDate;
import java.util.List;

/**
 * Alta de un pedido.
 *
 * NO se reciben total, anticipo ni cantidad de prendas: el total y las
 * prendas se calculan en el servidor desde los detalles, y el anticipo
 * solo existe a traves de pagos verificados (ver PagoService). Asi el
 * cliente de la API no puede mandar un total que no cuadre con sus lineas.
 *
 * nroHoja es opcional: si viene vacio se genera PED-AAAA-NNNN.
 */
public record PedidoRequest(
        @Size(max = 30) String nroHoja,
        @NotNull Integer idCliente,
        @NotNull Integer idAsesor,
        @NotBlank @Pattern(regexp = "Estándar|Premium|Élite",
                message = "La linea debe ser Estándar, Premium o Élite") String linea,
        @NotNull @FutureOrPresent LocalDate fechaEntregaEstimada,
        String observaciones,
        @NotEmpty @Valid List<DetallePedidoRequest> detalles,
        @Size(max = 500, message = "El motivo del precio admite hasta 500 caracteres") String motivoPrecio
) {
    /** Sin motivo de precio (todas las lineas a precio de catalogo o mas). */
    public PedidoRequest(String nroHoja, Integer idCliente, Integer idAsesor, String linea,
                         LocalDate fechaEntregaEstimada, String observaciones, List<DetallePedidoRequest> detalles) {
        this(nroHoja, idCliente, idAsesor, linea, fechaEntregaEstimada, observaciones, detalles, null);
    }
}
