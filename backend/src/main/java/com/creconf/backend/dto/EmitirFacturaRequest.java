package com.creconf.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** NIT o CI y razon social del comprador, tal como van impresos en la factura. */
public record EmitirFacturaRequest(
        @NotNull Integer idPedido,
        @NotBlank @Size(max = 20) String nitCi,
        @NotBlank @Size(max = 120) String razonSocial,
        /** V18: "Descripción de lo facturado" (se imprime). Vacia = texto por defecto con el nº de hoja. */
        @Size(max = 500, message = "La descripción admite hasta 500 caracteres") String descripcion
) {
}
