package com.creconf.backend.seguridad;

import com.creconf.backend.exception.ReglaDeNegocioException;

/**
 * Politica de contraseñas, la misma en todos lados (restablecer por correo,
 * cambiarla estando conectado, o que la ponga el administrador).
 * V28 (empresa grande): minimo 10 caracteres, con al menos una letra y un numero, que no sea
 * una contraseña comun ni contenga "creconf", y que no pase de 72 bytes (lo que BCrypt usa; mas
 * alla lo ignoraria). Las contraseñas ya guardadas siguen sirviendo: la regla vale al cambiarlas.
 */
public final class PoliticaContrasena {

    public static final int MINIMO = 10;
    public static final int MAXIMO = 64;
    /** BCrypt solo usa los primeros 72 bytes: una contraseña mas larga se rechaza (no se corta en silencio). */
    public static final int MAXIMO_BYTES = 72;
    public static final String MENSAJE =
            "La contraseña debe tener entre 10 y 64 caracteres, con al menos una letra y un número, "
                    + "y no puede ser una contraseña común ni contener «creconf»";

    /** Las mas usadas (y las de la empresa): se comparan sin mayusculas. */
    private static final java.util.Set<String> COMUNES = java.util.Set.of(
            "password1", "password12", "password123", "contraseña1", "contrasena1", "contrasena123",
            "qwerty1234", "qwerty12345", "abc1234567", "abcd123456", "1234567890a", "a123456789",
            "123456789a", "iloveyou12", "admin12345", "administrador1", "bolivia123", "bolivia2026",
            "santacruz1", "santacruz123", "uniformes1", "uniformes123", "welcome123", "bienvenido1");

    private PoliticaContrasena() {
    }

    public static boolean cumple(String contrasena) {
        if (contrasena == null) {
            return false;
        }
        String minusculas = contrasena.toLowerCase(java.util.Locale.ROOT);
        return contrasena.length() >= MINIMO
                && contrasena.length() <= MAXIMO
                && contrasena.getBytes(java.nio.charset.StandardCharsets.UTF_8).length <= MAXIMO_BYTES
                && contrasena.chars().anyMatch(Character::isLetter)
                && contrasena.chars().anyMatch(Character::isDigit)
                && !COMUNES.contains(minusculas)
                && !minusculas.contains("creconf");
    }

    public static void exigir(String contrasena) {
        if (!cumple(contrasena)) {
            throw new ReglaDeNegocioException(MENSAJE);
        }
    }
}
