package com.creconf.backend.dto;

import java.util.List;

/**
 * Una tabla para descargar en PDF o en hoja de calculo (.xlsx: se abre en Excel y en Google Sheets).
 * Las pantallas arman la tabla con LO MISMO que muestran (mismos filtros); el servicio solo la escribe.
 */
public final class Exportacion {

    private Exportacion() {
    }

    /** Como se escribe cada columna: en la hoja de calculo los numeros y fechas quedan como numeros y fechas. */
    public enum Tipo {
        TEXTO, ENTERO, NUMERO, DINERO, PORCENTAJE, FECHA, FECHA_HORA
    }

    public enum Formato {
        PDF("pdf", "application/pdf"),
        XLSX("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

        public final String extension;
        public final String mime;

        Formato(String extension, String mime) {
            this.extension = extension;
            this.mime = mime;
        }
    }

    public record Columna(String nombre, Tipo tipo) {
        public static Columna texto(String nombre) {
            return new Columna(nombre, Tipo.TEXTO);
        }

        public static Columna entero(String nombre) {
            return new Columna(nombre, Tipo.ENTERO);
        }

        public static Columna numero(String nombre) {
            return new Columna(nombre, Tipo.NUMERO);
        }

        public static Columna dinero(String nombre) {
            return new Columna(nombre, Tipo.DINERO);
        }

        public static Columna porcentaje(String nombre) {
            return new Columna(nombre, Tipo.PORCENTAJE);
        }

        public static Columna fecha(String nombre) {
            return new Columna(nombre, Tipo.FECHA);
        }

        public static Columna fechaHora(String nombre) {
            return new Columna(nombre, Tipo.FECHA_HORA);
        }
    }

    /**
     * titulo: lo que se descarga ("Ventas mensuales 2026"); subtitulo: los filtros aplicados (opcional).
     * Cada fila tiene un valor por columna: String, Number, LocalDate u OffsetDateTime (null = vacio).
     */
    public record Tabla(String titulo, String subtitulo, List<Columna> columnas, List<List<Object>> filas) {
    }
}
