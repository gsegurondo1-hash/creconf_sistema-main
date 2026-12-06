package com.creconf.backend.dto;

import jakarta.validation.constraints.*;

public record ProveedorRequest(
        @NotBlank @Size(max = 150) String nombre,
        @Size(max = 100) String contacto,
        @Size(max = 30) String telefono,
        @Email @Size(max = 100) String email
) {
}
