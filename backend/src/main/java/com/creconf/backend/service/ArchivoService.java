package com.creconf.backend.service;

import com.creconf.backend.dto.Archivos;

/**
 * Archivos que se suben al sistema (V18). Por ahora imagenes (comprobantes de pago);
 * mas adelante pautas, muestras y listas. El contenido va al AlmacenArchivos configurado.
 */
public interface ArchivoService {

    /**
     * Guarda una imagen PNG, JPG o WebP (se reconoce por su contenido, no por el nombre) de hasta
     * creconf.archivos.max-mb. carpeta agrupa los archivos (por ejemplo "comprobantes").
     * Devuelve el id del archivo. Lanza ReglaDeNegocioException si no es una imagen o pesa demasiado.
     */
    Integer guardarImagen(Archivos.Subido archivo, String carpeta, Integer idUsuario);

    /**
     * V22: guarda una hoja de calculo de respaldo (.xlsx, .xls, .ods o .csv, reconocida por su
     * contenido) de hasta creconf.archivos.max-mb. No se procesa: solo se guarda para descargarla.
     */
    Integer guardarHojaDeCalculo(Archivos.Subido archivo, String carpeta, Integer idUsuario);

    Archivos.Contenido leer(Integer idArchivo);
}
