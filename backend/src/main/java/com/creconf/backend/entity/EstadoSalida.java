package com.creconf.backend.entity;

import java.time.LocalDate;

/** Estado de una salida del taller (V25). No se guarda: sale de la fecha comprometida y de la devolucion. */
public enum EstadoSalida {
    FUERA("Fuera"),
    VENCE_HOY("Vence hoy"),
    VENCIDO("Vencido"),
    DEVUELTO("Devuelto");

    private final String texto;

    EstadoSalida(String texto) {
        this.texto = texto;
    }

    public String getTexto() {
        return texto;
    }

    public static EstadoSalida de(boolean devuelto, LocalDate compromiso, LocalDate hoy) {
        if (devuelto) {
            return DEVUELTO;
        }
        int c = compromiso.compareTo(hoy);
        return c < 0 ? VENCIDO : c == 0 ? VENCE_HOY : FUERA;
    }
}
