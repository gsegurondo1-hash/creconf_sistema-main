package com.creconf.backend.service;

import jakarta.validation.constraints.NotBlank;

/**
 * Recuperar la contraseña por correo: se pide con el correo, llega un
 * enlace de un solo uso que vence, y con el se elige una contraseña nueva.
 */
public interface RecuperacionService {

    /** Lo que se le dice SIEMPRE a quien pide el enlace, exista o no el correo. */
    String RESPUESTA_SOLICITUD = "Si el correo está registrado, te enviamos un enlace";

    String ENLACE_NO_SIRVE = "El enlace venció o ya fue usado. Pide uno nuevo.";

    /**
     * Pide el enlace. Nunca falla ni devuelve nada distinto segun el correo
     * exista o no (para no revelar que correos estan registrados). Solo envia
     * si la cuenta existe, esta habilitada y no paso el limite por hora.
     */
    void solicitar(@NotBlank String correo);

    /** true si el enlace existe, no vencio y no se uso. */
    boolean enlaceVigente(String token);

    /**
     * Guarda la contraseña nueva. El enlace queda usado, los demas enlaces del
     * usuario se invalidan, el contador de intentos vuelve a 0 y se quita el bloqueo.
     * Lanza ReglaDeNegocioException si el enlace no sirve o la contraseña no cumple la politica.
     */
    void restablecer(String token, String contrasenaNueva);

    /**
     * El administrador envia a un usuario el enlace para crear su contraseña
     * (alta de usuario o "reenviar enlace"). Vale mas tiempo que el de
     * recuperacion (creconf.seguridad.horas-validez-invitacion) y no cuenta
     * para el limite por hora. Los enlaces anteriores del usuario dejan de servir.
     * Lanza ReglaDeNegocioException si el correo no se pudo enviar.
     */
    void enviarInvitacion(Integer idUsuario);
}
