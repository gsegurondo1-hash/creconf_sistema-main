package com.creconf.backend.dto;

import com.creconf.backend.entity.TipoEntrega;
import jakarta.validation.constraints.*;

import java.time.OffsetDateTime;

/**
 * Programa la entrega de un pedido listo. Para Envio Nacional la empresa de
 * transporte es obligatoria; para Retiro en Almacen la direccion es opcional.
 */
public record ProgramarDespachoRequest(
        @NotNull Integer idPedido,
        @NotNull Integer idUsuarioRegistra,
        @NotNull TipoEntrega tipoEntrega,
        @Size(max = 100) String empresaTransporte,
        @NotBlank @Size(max = 100) String ciudadDestino,
        String direccionDestino,
        @NotNull @FutureOrPresent OffsetDateTime fechaProgramada
) {
}
