package com.creconf.backend.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/** Produccion por areas (V24): flujo del taller, recorrido de cada pedido, tablero, metricas y bajada a ATC. */
public final class Taller {

    private Taller() {
    }

    /** Area del flujo. usos = pasos de pedidos que la usaron (si es 0 se puede eliminar). */
    public record Area(Integer idArea, String nombre, int orden, BigDecimal metaHoras, boolean habilitada, long usos) {
    }

    /** Un paso del recorrido de un pedido. horas = las reales o, si sigue adentro, las que lleva. */
    public record Paso(Integer idPedidoArea, int orden, String area, OffsetDateTime entrada, OffsetDateTime salida,
                       BigDecimal horas, BigDecimal metaHoras, boolean demorado, String registroEntrada, String registroSalida,
                       String observacion) {
        public boolean adentro() {
            return entrada != null && salida == null;
        }

        public boolean terminado() {
            return salida != null;
        }
    }

    /** Pedido en el tablero: en un area, esperando entrar a la siguiente, por iniciar o listo para ATC. */
    public record PedidoTaller(Integer idPedido, String nroHoja, String cliente, int prendas, LocalDate fechaEntrega,
                               String area, OffsetDateTime desde, BigDecimal horas, BigDecimal metaHoras, boolean demorado,
                               String nota) {
    }

    public record Columna(Integer idArea, String area, BigDecimal metaHoras, List<PedidoTaller> adentro,
                          List<PedidoTaller> porEntrar) {
    }

    /**
     * porIniciar = en "Coordinando Lista" con su lista confirmada; listosParaAtc = pasaron por todas
     * sus areas y esperan bajar a ATC; flujoAnterior = pedidos que siguen con las 5 etapas fijas.
     */
    public record Tablero(List<PedidoTaller> porIniciar, List<Columna> areas, List<PedidoTaller> listosParaAtc,
                          long flujoAnterior) {
    }

    public record Bajar(Integer idPedido, boolean completo, Integer prendasContadas, String observacion,
                        Integer idEmpleadoRecibe) {
    }

    public record Bajada(Integer idBajada, Integer idPedido, String nroHoja, String cliente, OffsetDateTime fecha,
                         boolean completo, Integer prendasContadas, int prendasPedido, String observacion, String entrega,
                         String recibe) {
    }

    /** Metricas de un area en el periodo (pasos cerrados): promedio de horas y cuantos pasaron la meta. */
    public record Metrica(String area, long pasos, BigDecimal promedioHoras, BigDecimal metaHoras, long demorados) {
    }
}
