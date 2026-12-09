package com.creconf.backend.dto;

import java.time.LocalDate;
import java.time.OffsetDateTime;

/** Control de asistencia de empleados (V31, CU32). */
public final class Asistencias {

    private Asistencias() {
    }

    /** Una asistencia; minutos es null mientras no haya hora de salida. */
    public record Fila(Integer idAsistencia, Integer idEmpleado, String empleado, String area, LocalDate fecha,
                       OffsetDateTime horaEntrada, OffsetDateTime horaSalida, String observacion, Long minutos) {

        public boolean abierta() {
            return horaSalida == null;
        }
    }

    /** Resumen de horas de un empleado en el periodo (solo cuentan las jornadas cerradas). */
    public record Resumen(Integer idEmpleado, String empleado, String area, long dias, long minutosTotales,
                          long sinSalida) {
    }
}
