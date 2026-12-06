package com.creconf.backend.dto;

/** Archivos que sube o descarga la pantalla (comprobantes, pautas, muestras...). */
public final class Archivos {

    private Archivos() {
    }

    /** Lo que llega de la pantalla: nombre del archivo, tipo que dice el navegador y el contenido. */
    public record Subido(String nombre, String tipoMime, byte[] datos) {
        public boolean vacio() {
            return datos == null || datos.length == 0;
        }
    }

    /** Lo que se devuelve para mostrarlo o descargarlo. */
    public record Contenido(Integer idArchivo, String nombre, String tipoMime, byte[] datos) {
    }
}
