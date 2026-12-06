package com.creconf.backend.service.impl;

import com.creconf.backend.seguridad.SeguridadProperties;
import com.creconf.backend.service.CorreoService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.mail.MailSendException;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * Envia por la API HTTP de Brevo (POST /v3/smtp/email, por el puerto 443).
 * Se usa en la nube porque el plan gratis de Render bloquea los puertos SMTP
 * (25, 465 y 587). Se activa con creconf.correo.proveedor=brevo.
 * Igual que el envio por SMTP, el log solo dice a quien y con que asunto:
 * el cuerpo lleva enlaces con token y NUNCA se escribe en el log.
 */
@Service
@ConditionalOnProperty(name = "creconf.correo.proveedor", havingValue = "brevo")
@Slf4j
public class CorreoBrevoServiceImpl implements CorreoService {

    private static final Duration ESPERA_CONEXION = Duration.ofSeconds(5);
    private static final Duration ESPERA_RESPUESTA = Duration.ofSeconds(15);
    /** Lo que se copia al log de la respuesta de error de Brevo ({"code":..,"message":..}). */
    private static final int MAX_DETALLE = 300;

    private final RestClient cliente;
    private final SeguridadProperties propiedades;

    @Autowired
    public CorreoBrevoServiceImpl(
            @Value("${creconf.correo.brevo.url:https://api.brevo.com/v3/smtp/email}") String url,
            @Value("${creconf.correo.brevo.api-key}") String apiKey,
            SeguridadProperties propiedades) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("Falta la clave de Brevo (variable de entorno BREVO_API_KEY)");
        }
        JdkClientHttpRequestFactory fabrica = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(ESPERA_CONEXION).build());
        fabrica.setReadTimeout(ESPERA_RESPUESTA);
        this.cliente = RestClient.builder()
                .requestFactory(fabrica)
                .baseUrl(url)
                .defaultHeader("api-key", apiKey.trim())
                .defaultHeader("accept", MediaType.APPLICATION_JSON_VALUE)
                .build();
        this.propiedades = propiedades;
    }

    @Override
    public void enviar(String para, String asunto, String texto, String html) {
        Map<String, Object> cuerpo = Map.of(
                "sender", Map.of("email", propiedades.getRemitente(), "name", "CRECONF"),
                "to", List.of(Map.of("email", para)),
                "subject", asunto,
                "textContent", texto,
                "htmlContent", html);
        try {
            cliente.post()
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(cuerpo)
                    .retrieve()
                    .toBodilessEntity();
            log.info("Correo enviado a {}: {}", para, asunto);
        } catch (RestClientResponseException e) {
            // La respuesta de error de Brevo trae un codigo y un mensaje, no el correo que se le mando.
            throw new MailSendException("Brevo rechazó el correo (HTTP " + e.getStatusCode().value() + "): "
                    + recortar(e.getResponseBodyAsString()));
        } catch (RestClientException e) {
            throw new MailSendException("No se pudo conectar con Brevo (" + e.getClass().getSimpleName() + ")");
        }
    }

    private static String recortar(String detalle) {
        if (detalle == null) {
            return "";
        }
        String limpio = detalle.replaceAll("\\s+", " ").trim();
        return limpio.length() <= MAX_DETALLE ? limpio : limpio.substring(0, MAX_DETALLE) + "…";
    }
}
