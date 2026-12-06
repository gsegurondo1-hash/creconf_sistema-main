package com.creconf.backend.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/** Pautas, muestras y control mensual de diseño (V21). */
public final class Disenos {

    private Disenos() {
    }

    /** Imagen de referencia de las pautas. */
    public record PautaImagen(Integer idPautaImagen, Integer idArchivo, String nombre, OffsetDateTime fecha, String subidaPor) {
    }

    /** Una version de la muestra (v1, v2...). */
    public record Muestra(int version, Integer idArchivo, String comentario, OffsetDateTime fecha, String subidaPor) {
    }

    /**
     * Control mensual por diseñador: diseños asignados en el mes, cuantos se aprobaron (de esos),
     * revisiones que pidio el cliente y el tiempo promedio de respuesta (asignacion -> aprobacion).
     */
    public record ResumenMensual(int anio, int mes, String disenador, long asignados, long aprobados, long revisiones,
                                 BigDecimal promedioHoras) {
    }
}
