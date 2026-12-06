package com.creconf.backend.service.impl;

import com.creconf.backend.seguridad.SeguridadProperties;
import com.creconf.backend.service.CorreoService;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.mail.MailPreparationException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;

/**
 * Envia por SMTP (spring.mail.*): en desarrollo, a Mailpit. Es el envio por
 * defecto; se reemplaza por Brevo con creconf.correo.proveedor=brevo.
 * El log solo dice a quien y con que asunto:
 * el cuerpo lleva enlaces con token y NUNCA se escribe en el log.
 */
@Service
@ConditionalOnProperty(name = "creconf.correo.proveedor", havingValue = "smtp", matchIfMissing = true)
@RequiredArgsConstructor
@Slf4j
public class CorreoSmtpServiceImpl implements CorreoService {

    /** Opcional: sin spring.mail.host no hay JavaMailSender (por ejemplo, en las pruebas). */
    private final ObjectProvider<JavaMailSender> remitenteSmtp;
    private final SeguridadProperties propiedades;

    @Override
    public void enviar(String para, String asunto, String texto, String html) {
        JavaMailSender smtp = remitenteSmtp.getIfAvailable();
        if (smtp == null) {
            throw new IllegalStateException("El correo no está configurado (falta spring.mail.host)");
        }
        try {
            MimeMessage mensaje = smtp.createMimeMessage();
            MimeMessageHelper ayudante = new MimeMessageHelper(mensaje, true, StandardCharsets.UTF_8.name());
            ayudante.setFrom(propiedades.getRemitente());
            ayudante.setTo(para);
            ayudante.setSubject(asunto);
            ayudante.setText(texto, html);
            smtp.send(mensaje);
            log.info("Correo enviado a {}: {}", para, asunto);
        } catch (MessagingException e) {
            throw new MailPreparationException("No se pudo armar el correo", e);
        }
    }
}
