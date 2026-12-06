package com.creconf.backend.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * V28 — Prospectos (flujo del cliente): la persona llega por primera vez, deja un deposito que
 * inicia la coordinacion del diseño (anticipo de diseño) y eso NO es todavia un pedido. Cuando
 * aprueba el diseño y confirma, el prospecto se vuelve pedido formal (numero PED-…).
 */
public final class Prospectos {

    private Prospectos() {
    }

    /**
     * Datos del prospecto. idCliente puede venir vacio solo cuando el cliente se registra en el mismo
     * paso (ProspectoService#nuevoCliente). La fecha es tentativa: se fija de verdad al confirmar.
     */
    public record Nuevo(
            Integer idCliente,
            @NotNull(message = "Elige el asesor") Integer idAsesor,
            @NotBlank @Pattern(regexp = "Estándar|Premium|Élite",
                    message = "La linea debe ser Estándar, Premium o Élite") String linea,
            @NotNull(message = "Pon una fecha tentativa de entrega") @FutureOrPresent LocalDate fechaTentativa,
            @Size(max = 2000, message = "La descripción admite hasta 2000 caracteres") String descripcion
    ) {
        public Nuevo conCliente(Integer id) {
            return new Nuevo(id, idAsesor, linea, fechaTentativa, descripcion);
        }
    }

    /** Primer deposito (anticipo de diseño). El efectivo cuenta de inmediato; el QR espera verificacion. */
    public record Deposito(
            @NotNull(message = "Escribe el monto del depósito")
            @DecimalMin(value = "0.01", message = "El monto debe ser mayor a cero")
            @Digits(integer = 10, fraction = 2) BigDecimal monto,
            @NotBlank @Pattern(regexp = "Efectivo|QR", message = "Metodo de pago: Efectivo o QR") String metodoPago,
            @Size(max = 100) String nroComprobanteQr,
            @Size(max = 500) String detalle
    ) {
    }

    /** Confirmar el prospecto como pedido: ya con prendas, precios y fecha de entrega real. */
    public record Confirmar(
            @NotBlank @Pattern(regexp = "Estándar|Premium|Élite",
                    message = "La linea debe ser Estándar, Premium o Élite") String linea,
            @NotNull(message = "Pon la fecha de entrega") @FutureOrPresent LocalDate fechaEntrega,
            @NotEmpty(message = "Agrega al menos una prenda") @Valid List<DetallePedidoRequest> detalles,
            @Size(max = 500, message = "El motivo del precio admite hasta 500 caracteres") String motivoPrecio,
            @Size(max = 2000) String observaciones
    ) {
    }
}
