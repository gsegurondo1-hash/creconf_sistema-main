package com.creconf.backend.service;

import com.creconf.backend.seguridad.SeguridadProperties;
import com.creconf.backend.service.impl.CorreoBrevoServiceImpl;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mail.MailException;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * El envio por Brevo contra un servidor HTTP de mentira levantado en la
 * propia prueba: no sale nada a internet ni hace falta una clave real.
 */
class CorreoBrevoTest {

    private static final String TOKEN = "tokenSecreto123";
    private static final String TEXTO = "Abre http://localhost:8080/restablecer-contrasena?token=" + TOKEN;
    private static final String HTML = "<a href=\"http://localhost:8080/restablecer-contrasena?token=" + TOKEN + "\">Abrir</a>";

    private HttpServer servidor;
    private volatile int estado = 201;
    private volatile String respuesta = "{\"messageId\":\"<1@relay>\"}";
    private final AtomicReference<String> claveRecibida = new AtomicReference<>();
    private final AtomicReference<String> cuerpoRecibido = new AtomicReference<>();

    @BeforeEach
    void levantarServidor() throws IOException {
        servidor = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        servidor.createContext("/v3/smtp/email", intercambio -> {
            claveRecibida.set(intercambio.getRequestHeaders().getFirst("api-key"));
            cuerpoRecibido.set(new String(intercambio.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] bytes = respuesta.getBytes(StandardCharsets.UTF_8);
            intercambio.getResponseHeaders().add("Content-Type", "application/json");
            intercambio.sendResponseHeaders(estado, bytes.length);
            intercambio.getResponseBody().write(bytes);
            intercambio.close();
        });
        servidor.start();
    }

    @AfterEach
    void apagarServidor() {
        servidor.stop(0);
    }

    private CorreoService brevo(String url) {
        SeguridadProperties propiedades = new SeguridadProperties();
        propiedades.setRemitente("avisos@creconf.com");
        return new CorreoBrevoServiceImpl(url, "clave-de-prueba", propiedades);
    }

    private String url() {
        return "http://localhost:" + servidor.getAddress().getPort() + "/v3/smtp/email";
    }

    @Test
    void enviaElCorreoConLaClaveYElFormatoDeBrevo() throws Exception {
        brevo(url()).enviar("ventas@creconf.com", "CRECONF: restablecer tu contraseña", TEXTO, HTML);

        assertThat(claveRecibida.get()).isEqualTo("clave-de-prueba");
        JsonNode json = new ObjectMapper().readTree(cuerpoRecibido.get());
        assertThat(json.at("/sender/email").asText()).isEqualTo("avisos@creconf.com");
        assertThat(json.at("/to/0/email").asText()).isEqualTo("ventas@creconf.com");
        assertThat(json.at("/subject").asText()).isEqualTo("CRECONF: restablecer tu contraseña");
        assertThat(json.at("/textContent").asText()).isEqualTo(TEXTO);
        assertThat(json.at("/htmlContent").asText()).isEqualTo(HTML);
    }

    @Test
    void siBrevoRechazaElCorreoFallaSinRevelarElToken() {
        estado = 401;
        respuesta = "{\"code\":\"unauthorized\",\"message\":\"Key not found\"}";

        assertThatThrownBy(() -> brevo(url()).enviar("ventas@creconf.com", "Asunto", TEXTO, HTML))
                .isInstanceOf(MailException.class)
                .hasMessageContaining("401")
                .hasMessageContaining("unauthorized")
                .hasMessageNotContaining(TOKEN);
    }

    @Test
    void siNoHayConexionFallaSinRevelarElToken() {
        String urlApagada = url();
        servidor.stop(0);

        assertThatThrownBy(() -> brevo(urlApagada).enviar("ventas@creconf.com", "Asunto", TEXTO, HTML))
                .isInstanceOf(MailException.class)
                .hasMessageContaining("No se pudo conectar con Brevo")
                .hasMessageNotContaining(TOKEN);
    }

    @Test
    void sinClaveNoArranca() {
        assertThatThrownBy(() -> new CorreoBrevoServiceImpl(url(), " ", new SeguridadProperties()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("BREVO_API_KEY");
    }
}
