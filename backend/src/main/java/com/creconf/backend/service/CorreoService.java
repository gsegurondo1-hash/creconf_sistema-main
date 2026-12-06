package com.creconf.backend.service;

/**
 * Envio de correos del sistema. Hay dos implementaciones y se elige con
 * creconf.correo.proveedor: "smtp" (desarrollo: llegan a Mailpit,
 * http://localhost:8025) o "brevo" (nube: API HTTP de Brevo). Quien envia
 * (recuperacion, invitaciones) no sabe cual se usa.
 */
public interface CorreoService {

    /**
     * Envia un correo con version de texto y version HTML.
     * Lanza una excepcion (MailException o IllegalStateException) si no se pudo enviar;
     * su mensaje nunca lleva el cuerpo del correo (ahi va el enlace con el token).
     */
    void enviar(String para, String asunto, String texto, String html);
}
