package com.creconf.backend.service;

/**
 * Donde vive el contenido de los archivos. Dos implementaciones, elegidas por
 * creconf.archivos.proveedor: carpeta local (desarrollo) y Supabase Storage (produccion).
 * Las reglas (que se acepta, quien sube) estan en ArchivoService, no aqui.
 */
public interface AlmacenArchivos {

    /** "local" o "supabase" (se guarda en archivo.proveedor). */
    String proveedor();

    void guardar(String clave, String tipoMime, byte[] datos);

    byte[] leer(String clave);

    void eliminar(String clave);
}
