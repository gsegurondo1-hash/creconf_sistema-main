package com.creconf.backend.seguridad;

import java.util.Map;
import java.util.Optional;

/**
 * Mapeo fijo rol -> area de empleado. El rol decide con que permisos se
 * entra y el area es donde trabaja esa persona; van siempre juntos.
 * El rol Cliente no tiene area porque los clientes no inician sesion.
 */
public final class AreaPorRol {

    private static final Map<String, String> AREAS = Map.of(
            Roles.ADMINISTRADOR, "Gerencia",
            Roles.ASESOR, "Ventas",
            Roles.DISENADOR, "Diseño",
            Roles.PRODUCCION, "Producción",
            Roles.ALMACEN, "Almacén",
            Roles.COORDINADOR_LISTAS, "Coordinación de listas");

    private AreaPorRol() {
    }

    /** Area del rol dado en el nombre de la BD ("Diseñador" -> "Diseño"); vacio si el rol no es de empleado. */
    public static Optional<String> deNombreRolBd(String nombreRolBd) {
        return Optional.ofNullable(AREAS.get(Roles.desdeNombreBd(nombreRolBd)));
    }

    /** Solo los roles con area (empleados) pueden iniciar sesion. */
    public static boolean puedeIniciarSesion(String nombreRolBd) {
        return deNombreRolBd(nombreRolBd).isPresent();
    }
}
