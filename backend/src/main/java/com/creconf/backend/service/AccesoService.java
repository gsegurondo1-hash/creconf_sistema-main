package com.creconf.backend.service;

/**
 * Control de acceso: cuenta los intentos fallidos de login, bloquea la
 * cuenta por un tiempo y deja cada evento en la bitacora (sin contraseñas).
 * Lo llaman los eventos de Spring Security (EventosDeLogin).
 */
public interface AccesoService {

    /**
     * Contraseña incorrecta o correo inexistente. Si el correo existe suma un
     * intento y, al llegar al maximo, bloquea la cuenta.
     */
    void registrarLoginFallido(String correo);

    /** Login correcto: contador en 0, sin bloqueo, y guarda ultimo_acceso. */
    void registrarLoginCorrecto(Integer idUsuario);

    /** Minutos que faltan para que venza el bloqueo (redondeado hacia arriba); 0 si no esta bloqueada. */
    long minutosDeBloqueoRestantes(String correo);
}
