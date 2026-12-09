package com.creconf.backend.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** CU31 Repetir pedido anterior: lo que se precarga a partir de un pedido anterior del cliente. */
public final class Repeticiones {

    private Repeticiones() {
    }

    /** Una prenda del pedido anterior con el precio que tenia y el precio de catalogo de hoy. */
    public record Linea(Integer idVariante, String descripcion, int cantidad, BigDecimal precioAnterior,
                        BigDecimal precioVigente) {

        public BigDecimal subtotal() {
            return precioVigente.multiply(BigDecimal.valueOf(cantidad));
        }
    }

    /** Pedido que se crearia: lineas que siguen disponibles y las que se omiten (con el motivo). */
    public record Propuesta(Integer idPedidoOriginal, String nroHojaOriginal, Integer idCliente, String cliente,
                            String linea, String observaciones, LocalDate fechaEntrega, List<Linea> lineas,
                            List<String> omitidas) {

        public BigDecimal total() {
            return lineas.stream().map(Linea::subtotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        }

        public int prendas() {
            return lineas.stream().mapToInt(Linea::cantidad).sum();
        }
    }
}
