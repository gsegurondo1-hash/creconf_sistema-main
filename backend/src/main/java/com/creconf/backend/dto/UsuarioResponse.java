package com.creconf.backend.dto;

import java.time.OffsetDateTime;

/** Nunca incluye el password (ni el hash). */
public record UsuarioResponse(
        Integer idUsuario,
        Integer idRol,
        String nombreRol,
        String username,
        String nombre,
        String telefono,
        String email,
        String direccion,
        OffsetDateTime fechaRegistro,
        boolean habilitado
) {
}
