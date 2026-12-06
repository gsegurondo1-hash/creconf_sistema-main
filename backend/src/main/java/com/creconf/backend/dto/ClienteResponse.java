package com.creconf.backend.dto;

import java.time.LocalDate;
import java.time.OffsetDateTime;

/**
 * idUsuario y email son null si el cliente no tiene cuenta (lo normal desde V11).
 * V17: fechaNacimiento (opcional), fechaRegistro ("Cliente desde") y registradoPor
 * (nombre de quien lo registro; null si no se sabe).
 */
public record ClienteResponse(
        Integer idCliente,
        Integer idUsuario,
        String nombre,
        String telefono,
        String nroDocumento,
        String ciudad,
        String email,
        boolean habilitado,
        LocalDate fechaNacimiento,
        OffsetDateTime fechaRegistro,
        String registradoPor,
        /** V20: club aliado (null si no tiene) y su porcentaje de descuento. */
        Integer idAlianza,
        String alianza,
        java.math.BigDecimal porcentajeAlianza
) {
}
