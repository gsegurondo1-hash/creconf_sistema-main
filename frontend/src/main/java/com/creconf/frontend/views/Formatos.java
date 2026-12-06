package com.creconf.frontend.views;

import com.creconf.backend.config.TiempoConfig;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Formatos de pantalla (moneda y fechas al estilo boliviano). */
public final class Formatos {

    private static final Locale BOLIVIA = Locale.forLanguageTag("es-BO");
    /** Idioma de la interfaz (es-BO), para nombres de meses y dias. */
    public static final Locale LOCALE = BOLIVIA;
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter FECHA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");

    private Formatos() {
    }


    /** Horas como duracion legible: 3,5 -> "3 h 30 min"; 50 -> "2 d 2 h". */
    /** Minutos como "45 min", "2 h 5 min" o "1 d 3 h"; "—" si es null. */
    public static String duracionMinutos(Long minutos) {
        return minutos == null ? "—" : duracion(BigDecimal.valueOf(minutos).divide(BigDecimal.valueOf(60), 6, java.math.RoundingMode.HALF_UP));
    }

    public static String duracion(BigDecimal horas) {
        if (horas == null) {
            return "—";
        }
        long minutos = horas.multiply(BigDecimal.valueOf(60)).setScale(0, java.math.RoundingMode.HALF_UP).longValue();
        long d = minutos / (60 * 24);
        long h = (minutos / 60) % 24;
        long m = minutos % 60;
        if (d > 0) {
            return d + " d" + (h > 0 ? " " + h + " h" : "");
        }
        if (h > 0) {
            return h + " h" + (m > 0 ? " " + m + " min" : "");
        }
        return m + " min";
    }
    public static String bs(BigDecimal monto) {
        NumberFormat f = NumberFormat.getNumberInstance(BOLIVIA);
        f.setMinimumFractionDigits(2);
        f.setMaximumFractionDigits(2);
        return "Bs " + f.format(monto == null ? BigDecimal.ZERO : monto);
    }

    /** 15.38 -> "15,38%", 50.00 -> "50%" (coma decimal, como en Bolivia). Vacio si es null. */
    public static String porcentaje(BigDecimal valor) {
        if (valor == null) {
            return "";
        }
        NumberFormat f = NumberFormat.getNumberInstance(BOLIVIA);
        f.setMinimumFractionDigits(0);
        f.setMaximumFractionDigits(2);
        return f.format(valor) + "%";
    }

    public static String fecha(LocalDate fecha) {
        return fecha == null ? "" : FECHA.format(fecha);
    }

    /** En hora de Bolivia, sin importar la zona del servidor. */
    public static String fechaHora(OffsetDateTime momento) {
        return momento == null ? "" : FECHA_HORA.format(momento.atZoneSameInstant(TiempoConfig.ZONA_BOLIVIA));
    }

    /** Solo la hora (HH:mm), en hora de Bolivia. */
    public static String hora(OffsetDateTime momento) {
        return momento == null ? "" : HORA.format(momento.atZoneSameInstant(TiempoConfig.ZONA_BOLIVIA));
    }
}
