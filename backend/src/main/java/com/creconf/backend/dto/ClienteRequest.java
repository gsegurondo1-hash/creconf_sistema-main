package com.creconf.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/**
 * Datos de un cliente nuevo o editado. Desde V11 los clientes no inician sesion,
 * asi que registrar un cliente ya no crea un Usuario. fechaNacimiento (V17) es opcional.
 */
public record ClienteRequest(
        @NotBlank @Size(max = 150) String nombre,
        @Size(max = 30) String telefono,
        @NotBlank @Size(max = 30) String nroDocumento,
        @NotBlank @Size(max = 50) String ciudad,
        @Past(message = "El cumpleaños debe ser una fecha pasada") LocalDate fechaNacimiento
) {
}
