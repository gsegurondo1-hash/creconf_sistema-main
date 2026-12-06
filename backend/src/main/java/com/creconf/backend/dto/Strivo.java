package com.creconf.backend.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

/** Datos de la marca STRIVO: stock por talla/color y venta directa por unidad (V19). */
public final class Strivo {

    private Strivo() {
    }

    /** Una prenda STRIVO en una talla y color, con su precio y su stock. */
    public record Existencia(Integer idVariante, Integer idProducto, String codigo, String producto, String coleccion,
                             String talla, String color, BigDecimal precio, int cantidad, int stockMinimo) {
        public boolean bajo() {
            return cantidad <= stockMinimo;
        }

        public String descripcion() {
            return producto + " · " + talla + " · " + color;
        }
    }

    public record Movimiento(Integer idMovimiento, OffsetDateTime fecha, String tipo, int cantidad, String motivo,
                             String nroVenta, String usuario) {
    }

    public record LineaVenta(@NotNull Integer idVariante, @NotNull @Min(value = 1, message = "La cantidad mínima es 1") Integer cantidad) {
    }

    /**
     * Venta directa (pago unico). idCliente opcional (venta de mostrador). Para QR el numero de
     * comprobante es obligatorio; la imagen va aparte.
     */
    public record VentaRequest(
            Integer idCliente,
            @NotBlank @Pattern(regexp = "Efectivo|QR", message = "Método de pago: Efectivo o QR") String metodoPago,
            @Size(max = 100) String nroComprobanteQr,
            @Size(max = 500) String detalle,
            @NotEmpty(message = "Agrega al menos una prenda") @Valid List<LineaVenta> lineas
    ) {
    }

    public record LineaVendida(String producto, String talla, String color, int cantidad, BigDecimal precioUnitario,
                               BigDecimal subtotal) {
    }

    public record Venta(Integer idVenta, String nroVenta, OffsetDateTime fecha, String cliente, String vendedor,
                        BigDecimal total, String metodoPago, String nroComprobanteQr, Integer idArchivoComprobante,
                        String detalle, String estado, String motivoAnulacion, List<LineaVendida> lineas) {
        public boolean anulada() {
            return "Anulada".equals(estado);
        }

        public int prendas() {
            return lineas.stream().mapToInt(LineaVendida::cantidad).sum();
        }
    }
}
