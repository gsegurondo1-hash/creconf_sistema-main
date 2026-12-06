package com.creconf.backend.dto;

public record EmpleadoResponse(
        Integer idEmpleado,
        Integer idUsuario,
        String username,
        String nombre,
        String email,
        String telefono,
        String tipoContrato,
        String areaResponsable,
        boolean habilitado
) {
}
