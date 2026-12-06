package com.creconf.backend.dto;

import jakarta.validation.constraints.*;

/**
 * DTO de entrada para crear un usuario. La contrasena viaja en texto
 * plano SOLO en este DTO de entrada (por HTTPS/sesion Vaadin); el
 * Service la hashea con BCrypt antes de guardarla y nunca la devuelve.
 */
public record UsuarioCreateRequest(
        @NotNull Integer idRol,
        @NotBlank @Pattern(regexp = Usuarios.PATRON_USERNAME, message = Usuarios.MENSAJE_USERNAME) String username,
        @NotBlank @Size(max = 150) String nombre,
        @Size(max = 30) String telefono,
        @NotBlank @Email @Size(max = 100) String email,
        @NotBlank @Size(min = 8, max = 100) String password,
        String direccion
) {
}
