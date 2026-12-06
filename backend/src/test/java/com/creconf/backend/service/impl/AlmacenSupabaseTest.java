package com.creconf.backend.service.impl;

import com.creconf.backend.config.ArchivosProperties;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Supabase Storage contra un servidor HTTP de mentira (sin internet): reintentos, cache y errores. */
class AlmacenSupabaseTest {

    private HttpServer servidor;
    /** Respuestas que dara el servidor, en orden (codigo HTTP); vacio = 200. */
    private final Deque<Integer> respuestas = new ArrayDeque<>();
    private final List<String> pedidos = new ArrayList<>();
    private AlmacenSupabaseImpl almacen;

    @BeforeEach
    void levantar() throws IOException {
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/", ex -> {
            pedidos.add(ex.getRequestMethod() + " " + ex.getRequestURI().getPath()
                    + " " + ex.getRequestHeaders().getFirst("Authorization"));
            ex.getRequestBody().readAllBytes();
            Integer codigo = respuestas.poll();
            int c = codigo == null ? 200 : codigo;
            byte[] cuerpo = c == 409 ? "{\"error\":\"Duplicate\"}".getBytes()
                    : "GET".equals(ex.getRequestMethod()) ? "IMAGEN".getBytes() : "{}".getBytes();
            ex.sendResponseHeaders(c, cuerpo.length);
            ex.getResponseBody().write(cuerpo);
            ex.close();
        });
        servidor.start();
        ArchivosProperties p = new ArchivosProperties();
        p.getSupabase().setUrl("http://127.0.0.1:" + servidor.getAddress().getPort() + "/");
        p.getSupabase().setClave("clave-secreta");
        almacen = new AlmacenSupabaseImpl(p, 1);
    }

    @AfterEach
    void apagar() {
        servidor.stop(0);
    }

    @Test
    void guardar_reintentaSiSupabaseFallaUnMomento() {
        respuestas.add(503);
        respuestas.add(502);
        almacen.guardar("comprobantes/2026/11/a.jpg", "image/jpeg", new byte[]{1, 2, 3});
        assertThat(pedidos).hasSize(3);
        assertThat(pedidos.get(0)).isEqualTo("POST /storage/v1/object/creconf-archivos/comprobantes/2026/11/a.jpg Bearer clave-secreta");
    }

    @Test
    void claveNueva_sbSecret_vaSoloEnApikey() {
        ArchivosProperties p = new ArchivosProperties();
        p.getSupabase().setUrl("http://127.0.0.1:" + servidor.getAddress().getPort());
        p.getSupabase().setClave("sb_secret_abc123");
        new AlmacenSupabaseImpl(p, 1).guardar("x/n.jpg", "image/jpeg", new byte[]{1});
        assertThat(pedidos.get(0)).endsWith(" null"); // sin Authorization: Bearer
    }

    @Test
    void guardar_siElReintentoDiceQueYaExiste_esExito() {
        respuestas.add(500);
        respuestas.add(409); // el primer intento si llego
        almacen.guardar("x/b.jpg", "image/jpeg", new byte[]{1});
        assertThat(pedidos).hasSize(2);
    }

    @Test
    void erroresDelCliente_noSeReintentan() {
        respuestas.add(403);
        assertThatThrownBy(() -> almacen.guardar("x/c.jpg", "image/jpeg", new byte[]{1}))
                .hasMessageContaining("HTTP 403");
        assertThat(pedidos).hasSize(1);
    }

    @Test
    void sinRespuesta_trasTresIntentos_daUnErrorClaro() {
        respuestas.add(500);
        respuestas.add(500);
        respuestas.add(500);
        assertThatThrownBy(() -> almacen.leer("x/d.jpg")).hasMessageContaining("no pudo leer");
        assertThat(pedidos).hasSize(3);
    }

    @Test
    void leer_usaLaCache_yBorrarLaLimpia() {
        assertThat(almacen.leer("x/e.jpg")).isEqualTo("IMAGEN".getBytes());
        assertThat(almacen.leer("x/e.jpg")).isEqualTo("IMAGEN".getBytes());
        assertThat(pedidos).hasSize(1); // la segunda vez no se descargo

        respuestas.add(404);
        almacen.eliminar("x/e.jpg"); // si ya no estaba, no es error
        almacen.leer("x/e.jpg");
        assertThat(pedidos).hasSize(3);
    }
}
