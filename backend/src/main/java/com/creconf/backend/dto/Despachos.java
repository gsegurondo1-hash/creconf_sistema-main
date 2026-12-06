package com.creconf.backend.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.Map;

/** Fase 3.8: delivery propio, envios nacionales, vistas de seguimiento y constancia de entrega. */
public final class Despachos {

    private Despachos() {
    }

    /** Vistas filtradas de la pantalla de despacho. */
    public enum Vista {
        EN_ESPERA("En espera", "Programados que aún no salen (delivery y envíos)"),
        SIN_RECOGER("Listos sin recoger", "Retiro en oficina que el cliente todavía no recogió"),
        EN_RUTA("Delivery en ruta", "Con el repartidor, camino al cliente"),
        ENVIOS_NACIONALES("Envíos nacionales", "Por empresa de transporte, con su número de guía"),
        CON_RETRASO("Con retraso", "Ya pasó el día programado o la entrega comprometida"),
        ENTREGADOS("Entregados", "Entregados en los últimos 60 días");

        private final String titulo;
        private final String ayuda;

        Vista(String titulo, String ayuda) {
            this.titulo = titulo;
            this.ayuda = ayuda;
        }

        public String titulo() {
            return titulo;
        }

        public String ayuda() {
            return ayuda;
        }
    }

    /**
     * Sale el pedido: la hora la pone el sistema. Delivery local exige el repartidor; envio nacional
     * exige el numero de guia (el repartidor es opcional: quien lo lleva a la terminal).
     */
    public record Salir(@NotNull Integer idAgenda, @Size(max = 100) String repartidor, @Size(max = 60) String nroGuia) {
    }

    /**
     * Confirmacion de la entrega: quien recibio (obligatorio en retiro y delivery; en envio nacional
     * puede quedar vacio), su documento (opcional) y observaciones.
     */
    public record Entregar(@NotNull Integer idAgenda, @Size(max = 150) String recibidoPor,
                           @Size(max = 30) String documento, String observaciones) {
    }

    /** Cantidad por vista + pedidos listos que aun no tienen entrega programada. */
    public record Conteo(Map<Vista, Long> porVista, long porProgramar) {

        public long de(Vista v) {
            return porVista.getOrDefault(v, 0L);
        }
    }
}
