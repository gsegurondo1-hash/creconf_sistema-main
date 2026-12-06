package com.creconf.backend.service.impl;

import com.creconf.backend.config.ArchivosProperties;
import com.creconf.backend.service.AlmacenArchivos;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Archivos en Supabase Storage (produccion), por su API HTTP:
 *   POST/GET/DELETE {url}/storage/v1/object/{bucket}/{clave}
 * El bucket es PRIVADO: la app lee los archivos con la clave secreta y se los muestra
 * solo a quien tiene permiso en la pantalla (no hay enlaces publicos).
 * La clave llega por la variable de entorno SUPABASE_STORAGE_KEY (ver .env.example).
 *
 * Para que no falle con cortes momentaneos:
 * <ul>
 *   <li>Reintenta hasta 3 veces (espera 0,4 s y 1,2 s) si no hay conexion o Supabase responde 5xx / 429.
 *       Los errores 4xx (clave mala, bucket inexistente, archivo muy grande) no se reintentan.</li>
 *   <li>Si un reintento de SUBIR dice "ya existe" es porque el intento anterior si llego: cuenta como exito.</li>
 *   <li>Guarda en memoria las ultimas imagenes leidas (24 MB): cada archivo tiene una clave unica que no cambia,
 *       asi que no se vuelve a descargar lo mismo (menos espera y menos "egress" del plan).</li>
 *   <li>Al arrancar revisa que el bucket exista y avisa en el log si falta o la clave no sirve.</li>
 * </ul>
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "creconf.archivos.proveedor", havingValue = "supabase")
public class AlmacenSupabaseImpl implements AlmacenArchivos {

    private static final int INTENTOS = 3;
    private static final long CACHE_MAX_BYTES = 24L * 1024 * 1024;
    /** Un archivo mas grande que esto no se guarda en la cache (para que quepan varios). */
    private static final long CACHE_MAX_ARCHIVO = 4L * 1024 * 1024;

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private final String url;
    private final String bucket;
    private final String base;
    private final String clave;
    private final long esperaBaseMs;

    /** Ultimos archivos leidos, el menos usado sale primero. */
    private final LinkedHashMap<String, byte[]> cache = new LinkedHashMap<>(64, 0.75f, true);
    private long cacheBytes;

    @Autowired
    public AlmacenSupabaseImpl(ArchivosProperties propiedades) {
        this(propiedades, 400);
    }

    /** Para pruebas: espera entre reintentos configurable. */
    AlmacenSupabaseImpl(ArchivosProperties propiedades, long esperaBaseMs) {
        ArchivosProperties.Supabase s = propiedades.getSupabase();
        if (s.getUrl() == null || s.getUrl().isBlank() || s.getClave() == null || s.getClave().isBlank()) {
            throw new IllegalStateException("Falta configurar Supabase Storage (SUPABASE_URL y SUPABASE_STORAGE_KEY)");
        }
        this.url = s.getUrl().trim().replaceAll("/+$", "");
        this.bucket = s.getBucket();
        this.base = url + "/storage/v1/object/" + bucket + "/";
        this.clave = s.getClave().trim();
        this.esperaBaseMs = esperaBaseMs;
    }

    @Override
    public String proveedor() {
        return "supabase";
    }

    @Override
    public void guardar(String claveArchivo, String tipoMime, byte[] datos) {
        for (int intento = 1; ; intento++) {
            HttpRequest req = pedido(claveArchivo)
                    .header("Content-Type", tipoMime)
                    .header("x-upsert", "false")
                    .header("cache-control", "max-age=31536000") // la clave nunca cambia de contenido
                    .POST(HttpRequest.BodyPublishers.ofByteArray(datos))
                    .build();
            Respuesta r = enviar(req);
            if (r.ok()) {
                guardarEnCache(claveArchivo, datos);
                return;
            }
            if (intento > 1 && r.yaExiste()) {
                guardarEnCache(claveArchivo, datos);
                return; // el intento anterior si subio el archivo (se corto la respuesta)
            }
            if (!r.reintentable() || intento >= INTENTOS) {
                throw r.error("guardar");
            }
            esperar(intento);
        }
    }

    @Override
    public byte[] leer(String claveArchivo) {
        byte[] enCache = deCache(claveArchivo);
        if (enCache != null) {
            return enCache;
        }
        for (int intento = 1; ; intento++) {
            Respuesta r = enviar(pedido(claveArchivo).GET().build());
            if (r.ok()) {
                guardarEnCache(claveArchivo, r.cuerpo());
                return r.cuerpo();
            }
            if (!r.reintentable() || intento >= INTENTOS) {
                throw r.error("leer");
            }
            esperar(intento);
        }
    }

    @Override
    public void eliminar(String claveArchivo) {
        quitarDeCache(claveArchivo);
        for (int intento = 1; ; intento++) {
            Respuesta r = enviar(pedido(claveArchivo).DELETE().build());
            if (r.ok() || r.estado() == 404) {
                return; // ya no esta: es lo que se queria
            }
            if (!r.reintentable() || intento >= INTENTOS) {
                throw r.error("borrar");
            }
            esperar(intento);
        }
    }

    /** Al arrancar: revisa que el bucket exista y la clave sirva. Solo avisa en el log (la app arranca igual). */
    @EventListener(ApplicationReadyEvent.class)
    public void revisarBucket() {
        Respuesta r = enviar(autenticar(HttpRequest.newBuilder(URI.create(url + "/storage/v1/bucket/" + bucket))
                .timeout(Duration.ofSeconds(15))).GET().build());
        if (r.ok()) {
            String json = new String(r.cuerpo(), StandardCharsets.UTF_8).replace(" ", "");
            if (json.contains("\"public\":true")) {
                log.warn("Supabase Storage: el bucket '{}' es PUBLICO; debe ser privado (los comprobantes son datos de clientes)", bucket);
            } else {
                log.info("Supabase Storage listo: bucket privado '{}'", bucket);
            }
        } else if (r.estado() == 400 || r.estado() == 404) {
            log.error("Supabase Storage: no existe el bucket '{}'. Créalo (privado) en el panel de Supabase → Storage", bucket);
        } else if (r.estado() == 401 || r.estado() == 403) {
            log.error("Supabase Storage: la clave SUPABASE_STORAGE_KEY no es válida o no es la secreta "
                    + "(usa la Secret key 'sb_secret_...' o la antigua 'service_role')");
        } else {
            log.warn("Supabase Storage: no se pudo revisar el bucket '{}' ({})", bucket,
                    r.estado() == 0 ? "sin conexión" : "HTTP " + r.estado());
        }
    }

    // ------------------------------------------------------------------ HTTP

    private HttpRequest.Builder pedido(String claveArchivo) {
        return autenticar(HttpRequest.newBuilder(URI.create(base + claveArchivo)).timeout(Duration.ofSeconds(30)));
    }

    /**
     * Clave nueva de Supabase ("sb_secret_..."): va solo en el encabezado apikey (Supabase arma el permiso).
     * Clave antigua (service_role, un JWT "eyJ..."): va en apikey y en Authorization: Bearer.
     */
    private HttpRequest.Builder autenticar(HttpRequest.Builder b) {
        b.header("apikey", clave);
        if (!clave.startsWith("sb_")) {
            b.header("Authorization", "Bearer " + clave);
        }
        return b;
    }

    /** estado 0 = no hubo respuesta (sin conexion o tiempo agotado). */
    private record Respuesta(int estado, byte[] cuerpo) {

        boolean ok() {
            return estado / 100 == 2;
        }

        boolean reintentable() {
            return estado == 0 || estado == 429 || estado >= 500;
        }

        /** Supabase responde 409, o 400 con "Duplicate" en el cuerpo, si la clave ya existe. */
        boolean yaExiste() {
            return estado == 409 || (estado == 400 && new String(cuerpo, StandardCharsets.UTF_8).contains("Duplicate"));
        }

        IllegalStateException error(String accion) {
            return new IllegalStateException(estado == 0
                    ? "No hay conexión con Supabase Storage para " + accion + " el archivo"
                    : "Supabase Storage no pudo " + accion + " el archivo (HTTP " + estado + ")");
        }
    }

    private Respuesta enviar(HttpRequest req) {
        try {
            HttpResponse<byte[]> r = http.send(req, HttpResponse.BodyHandlers.ofByteArray());
            if (r.statusCode() / 100 != 2) {
                log.warn("Supabase Storage {} {} -> HTTP {}: {}", req.method(), req.uri().getPath(), r.statusCode(),
                        new String(r.body(), 0, Math.min(r.body().length, 200), StandardCharsets.UTF_8));
            }
            return new Respuesta(r.statusCode(), r.body());
        } catch (IOException e) {
            log.warn("Supabase Storage {} {}: {}", req.method(), req.uri().getPath(), e.toString());
            return new Respuesta(0, new byte[0]);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Se interrumpió la conexión con Supabase Storage", e);
        }
    }

    private void esperar(int intento) {
        try {
            Thread.sleep(esperaBaseMs * (intento == 1 ? 1 : 3));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Se interrumpió la conexión con Supabase Storage", e);
        }
    }

    // ------------------------------------------------------------------ cache

    private synchronized byte[] deCache(String claveArchivo) {
        return cache.get(claveArchivo);
    }

    private synchronized void guardarEnCache(String claveArchivo, byte[] datos) {
        if (datos == null || datos.length > CACHE_MAX_ARCHIVO) {
            return;
        }
        byte[] anterior = cache.put(claveArchivo, datos);
        cacheBytes += datos.length - (anterior == null ? 0 : anterior.length);
        Iterator<Map.Entry<String, byte[]>> it = cache.entrySet().iterator();
        while (cacheBytes > CACHE_MAX_BYTES && it.hasNext()) {
            cacheBytes -= it.next().getValue().length;
            it.remove();
        }
    }

    private synchronized void quitarDeCache(String claveArchivo) {
        byte[] anterior = cache.remove(claveArchivo);
        if (anterior != null) {
            cacheBytes -= anterior.length;
        }
    }
}
