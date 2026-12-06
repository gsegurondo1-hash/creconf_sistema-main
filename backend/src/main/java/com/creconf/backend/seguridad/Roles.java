package com.creconf.backend.seguridad;

import java.text.Normalizer;
import java.util.Locale;

/**
 * Nombres de rol tal como los ve Spring Security (sin tildes, en mayusculas).
 * Son constantes para poder usarlas en @RolesAllowed:
 * {@code @RolesAllowed({Roles.ADMINISTRADOR, Roles.ASESOR})}.
 */
public final class Roles {

    public static final String ADMINISTRADOR = "ADMINISTRADOR";
    public static final String ASESOR = "ASESOR";
    public static final String DISENADOR = "DISENADOR";
    public static final String PRODUCCION = "PRODUCCION";
    public static final String ALMACEN = "ALMACEN";
    /** V22: "Coordinador de listas". */
    public static final String COORDINADOR_LISTAS = "COORDINADOR_DE_LISTAS";
    public static final String CLIENTE = "CLIENTE";

    private Roles() {
    }

    /** "Diseñador" -> "DISENADOR", "Almacén" -> "ALMACEN". */
    public static String desdeNombreBd(String nombreRol) {
        return Normalizer.normalize(nombreRol, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .replaceAll("[^A-Za-z0-9]+", "_")
                .replaceAll("^_|_$", "")
                .toUpperCase(Locale.ROOT);
    }

    /** Autoridad de Spring Security: "ROLE_" + rol. */
    public static String autoridad(String rol) {
        return "ROLE_" + rol;
    }
}
