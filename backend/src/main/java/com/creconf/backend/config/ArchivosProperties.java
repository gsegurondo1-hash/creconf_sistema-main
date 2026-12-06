package com.creconf.backend.config;

import jakarta.validation.constraints.Min;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

/**
 * Donde se guardan los archivos subidos (prefijo creconf.archivos):
 *
 *   creconf.archivos.proveedor = local (por defecto, desarrollo) | supabase (produccion)
 *   creconf.archivos.carpeta   = carpeta de los archivos en modo local (fuera de git)
 *   creconf.archivos.max-mb    = tamaño maximo de una hoja de calculo
 *   creconf.archivos.max-mb-imagen = tamaño maximo de una imagen al subirla (luego se comprime)
 *   creconf.archivos.imagen.max-lado / .calidad / .max-megapixeles = optimizacion de imagenes
 *   creconf.archivos.supabase.url / .clave / .bucket = Supabase Storage (la clave llega por
 *   variable de entorno; nunca en el repositorio)
 */
@Component
@ConfigurationProperties(prefix = "creconf.archivos")
@Validated
@Getter
@Setter
public class ArchivosProperties {

    private String proveedor = "local";

    private String carpeta = "archivos";

    /** Maximo de una hoja de calculo (no se procesa). */
    @Min(1)
    private int maxMb = 5;

    /** Maximo de una IMAGEN al subirla (fotos del celular); luego se achica y comprime. */
    @Min(1)
    private int maxMbImagen = 10;

    private Imagen imagen = new Imagen();

    private Supabase supabase = new Supabase();

    /** Como se optimizan las imagenes antes de guardarlas (creconf.archivos.imagen.*). */
    @Getter
    @Setter
    public static class Imagen {
        /** Lado mas largo en pixeles; las mas grandes se achican (2000 px se ve nitido en PC y al imprimir A4). */
        private int maxLado = 2000;
        /** Calidad JPEG de 0 a 1 (0.85: sin perdida visible, 5-10 veces mas liviana que la foto del celular). */
        private float calidad = 0.85f;
        /** Se rechazan imagenes de mas megapixeles (protege la memoria del servidor de 512 MB). */
        private int maxMegapixeles = 30;
    }

    @Getter
    @Setter
    public static class Supabase {
        /** https://xxxx.supabase.co */
        private String url;
        /** Clave secreta (service_role) del proyecto: solo por variable de entorno. */
        private String clave;
        private String bucket = "creconf-archivos";
    }

    public long maxBytes() {
        return maxMb * 1024L * 1024L;
    }

    public long maxBytesImagen() {
        return maxMbImagen * 1024L * 1024L;
    }
}
