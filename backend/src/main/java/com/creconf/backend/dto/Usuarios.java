package com.creconf.backend.dto;

/** Reglas del nombre de usuario (username), las mismas que el CHECK de V12. */
public final class Usuarios {

    public static final String PATRON_USERNAME = "^[A-Za-z0-9._-]{3,30}$";
    public static final String MENSAJE_USERNAME =
            "El usuario debe tener de 3 a 30 caracteres: letras sin tilde, números, punto, guion o guion bajo";

    private Usuarios() {
    }

    /** Forma en que se guarda y se compara: sin espacios y en minusculas. */
    public static String normalizar(String username) {
        return username == null ? null : username.trim().toLowerCase(java.util.Locale.ROOT);
    }

    /** El correo se guarda igual que el usuario: sin espacios y en minusculas (Ventas@x.com = ventas@x.com). */
    public static String normalizarCorreo(String correo) {
        return normalizar(correo);
    }
}
