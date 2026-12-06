package com.creconf.backend.dto;

import jakarta.validation.constraints.*;

/** Crea el Empleado junto con su Usuario asociado. */
public record EmpleadoRequest(
        @NotNull Integer idRol,
        @NotBlank @Pattern(regexp = Usuarios.PATRON_USERNAME, message = Usuarios.MENSAJE_USERNAME) String username,
        @NotBlank @Size(max = 150) String nombre,
        @Size(max = 30) String telefono,
        @NotBlank @Email String email,
        @NotBlank @Size(min = 8, max = 100) String password,
        @NotBlank @Size(max = 50) String tipoContrato,
        @NotBlank @Size(max = 50) String areaResponsable
) {
}
