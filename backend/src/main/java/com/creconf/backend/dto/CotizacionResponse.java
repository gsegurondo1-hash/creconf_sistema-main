package com.creconf.backend.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * Proforma. V20: tipo, lineas con su ajuste por talla, promociones aplicadas y el descuento de la
 * alianza del cliente (quien la aplico). total = subtotal + totalPromociones - descuentoAlianza.
 * Las proformas anteriores a V20 no tienen lineas: solo el texto de detalle.
 */
public record CotizacionResponse(
        Integer idCotizacion,
        String nroProforma,
        Integer idCliente,
        String nombreCliente,
        Integer idAsesor,
        String nombreAsesor,
        OffsetDateTime fechaEmision,
        String detalle,
        BigDecimal total,
        String moneda,
        String tipo,
        BigDecimal subtotal,
        BigDecimal totalPromociones,
        BigDecimal descuentoAlianza,
        String alianza,
        BigDecimal porcentajeAlianza,
        String alianzaAplicadaPor,
        List<Linea> lineas,
        List<PromocionAplicada> promociones
) {
    public record Linea(String codigo, String producto, String marca, String talla, String color, int cantidad,
                        BigDecimal precioBase, BigDecimal ajusteTalla, BigDecimal precioUnitario, boolean negociado,
                        BigDecimal subtotal) {
    }

    public record PromocionAplicada(String nombre, String resumen, BigDecimal monto) {
    }

    public int prendas() {
        return lineas.stream().mapToInt(Linea::cantidad).sum();
    }
}
