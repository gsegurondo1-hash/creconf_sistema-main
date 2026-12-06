package com.creconf.backend.dto;

import com.creconf.backend.entity.TipoPago;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * Registro de un pago (V18).
 * tipoPago: uno de los 6 tipos; si viene vacio, PagoService pone el que corresponde al monto.
 * Si viene, se valida que calce (por ejemplo "Pago total" solo si cubre todo el pedido).
 * Para QR es obligatorio el numero de comprobante. detalle es texto libre.
 * La imagen del comprobante va aparte (PagoService#registrar con Archivos.Subido).
 */
public record PagoRequest(
        @NotNull Integer idPedido,
        @NotNull @DecimalMin(value = "0.01", message = "El monto debe ser mayor a cero")
        @Digits(integer = 10, fraction = 2) BigDecimal montoPagado,
        @NotBlank @Pattern(regexp = "Efectivo|QR", message = "Metodo de pago: Efectivo o QR") String metodoPago,
        TipoPago tipoPago,
        @Size(max = 100) String nroComprobanteQr,
        @Size(max = 500, message = "El detalle admite hasta 500 caracteres") String detalle
) {
}
