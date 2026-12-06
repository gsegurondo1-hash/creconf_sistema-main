package com.creconf.backend.dto;

import com.creconf.backend.entity.EstadoSalida;
import com.creconf.backend.entity.MoldeLista;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/** Salidas del taller (V25): muestras, tallajes prestados y otros, con su devolucion. */
public final class Salidas {

    private Salidas() {
    }

    public record Prenda(MoldeLista molde, String talla, String prenda, int cantidad) {
    }

    /** Lo que se registra al sacar algo del taller (la fecha y hora de salida las pone el sistema). */
    public record Registrar(String tipo, Integer idCliente, Integer idAsesor, Integer idEncargado, String descripcion,
                            String observacion, LocalDate fechaCompromiso, List<Prenda> prendas) {
    }

    /** Devolucion: quien recibe en el taller (empleado), quien la trajo y una observacion. */
    public record Devolver(Integer idSalida, Integer idEmpleadoRecibe, String devueltoPor, String observacion) {
    }

    public record Salida(Integer idSalida, String nroSalida, String tipo, OffsetDateTime fechaSalida, Integer idCliente,
                         String cliente, String asesor, String encargado, String descripcion, String observacion,
                         LocalDate fechaCompromiso, EstadoSalida estado, long diasDeAtraso, List<Prenda> prendas,
                         OffsetDateTime fechaDevolucion, String recibe, String devueltoPor, String observacionDevolucion,
                         String registro) {

        public int totalPrendas() {
            return prendas.stream().mapToInt(Prenda::cantidad).sum();
        }

        /** "3 Conjunto Hombre M · 1 Solo polera Niño 10" */
        public String resumen() {
            return String.join(" · ", prendas.stream()
                    .map(p -> p.cantidad() + " " + p.prenda() + " " + p.molde().getValorBd() + " " + p.talla()).toList());
        }
    }

    public record Conteo(long fuera, long venceHoy, long vencidas) {
    }
}
