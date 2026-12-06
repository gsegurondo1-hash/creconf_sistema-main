package com.creconf.backend.seguridad;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

/**
 * Valores ajustables de seguridad, en application.properties con el
 * prefijo creconf.seguridad (por ejemplo creconf.seguridad.max-intentos=5).
 */
@Component
@ConfigurationProperties(prefix = "creconf.seguridad")
@Validated
@Getter
@Setter
public class SeguridadProperties {

    /** Intentos fallidos seguidos que bloquean la cuenta. */
    @Min(1)
    private int maxIntentos = 5;

    /** Minutos que dura el bloqueo; vence solo. */
    @Min(1)
    private int minutosBloqueo = 15;

    /** Minutos que vale el enlace para restablecer la contraseña. */
    @Min(1)
    private int minutosValidezEnlace = 30;

    /** Solicitudes de recuperacion que se aceptan por correo en una hora. */
    @Min(1)
    private int maxSolicitudesPorHora = 3;

    /** Horas que vale la invitacion de un usuario nuevo para crear su contraseña. */
    @Min(1)
    private int horasValidezInvitacion = 48;

    /** Direccion publica de la app, sin barra final; con ella se arma el enlace del correo. */
    @NotBlank
    private String urlBase = "http://localhost:8080";

    /**
     * V28: clave (Base64 de 32 bytes) con la que se cifra el secreto de la verificacion en dos pasos.
     * Llega por variable de entorno (MFA_CLAVE); vacia = la verificacion en dos pasos no esta disponible.
     * Si se pierde o se cambia, quien la tenia activa debe volver a activarla.
     */
    private String claveMfa = "";

    /**
     * V29: si es true, el Administrador no puede usar el sistema sin la verificacion en dos pasos activa
     * (al entrar se lo lleva a Mi cuenta para activarla). En la nube: MFA_OBLIGATORIA_ADMIN.
     */
    private boolean mfaObligatoriaAdmin = false;

    /**
     * V29: intentos de inicio de sesion por direccion IP cada 15 minutos (de cualquier cuenta). Frena a
     * quien prueba muchas cuentas con una contraseña comun, que el bloqueo por cuenta no detecta.
     */
    @Min(1)
    private int maxLoginsPorIp = 30;

    /** Remitente de los correos que envia el sistema. */
    @NotBlank
    private String remitente = "no-responder@creconf.com";
}
