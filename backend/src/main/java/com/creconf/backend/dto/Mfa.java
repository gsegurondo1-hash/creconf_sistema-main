package com.creconf.backend.dto;

/** V28: verificacion en dos pasos. */
public final class Mfa {

    private Mfa() {
    }

    /**
     * Para activarla: el secreto (para escribirlo a mano en la app, en grupos de 4) y el enlace
     * otpauth:// que va en el codigo QR. Se muestran una sola vez.
     */
    public record Activacion(String secreto, String uri) {
    }
}
