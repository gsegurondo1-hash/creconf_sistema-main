package com.creconf.backend.dto;

import java.time.OffsetDateTime;
import java.util.Map;

/**
 * Un evento de auditoria. usuario es null cuando lo registro un trigger de la
 * BD (el trigger no sabe quien esta conectado en la aplicacion).
 */
public record BitacoraResponse(
        Long idBitacora,
        OffsetDateTime fechaEvento,
        String usuario,
        String tablaAfectada,
        Integer registroAfectado,
        String accion,
        Map<String, Object> datosAnteriores,
        Map<String, Object> datosNuevos
) {
}
