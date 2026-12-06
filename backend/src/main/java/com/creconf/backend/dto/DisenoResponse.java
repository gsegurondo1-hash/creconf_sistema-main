package com.creconf.backend.dto;

import com.creconf.backend.entity.EstadoDiseno;
import com.creconf.backend.entity.EstadoPedido;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record DisenoResponse(
        Integer idDiseno,
        String nroDiseno,
        Integer idPedido,
        String nroHoja,
        String nombreCliente,
        Integer idDisenador,
        String nombreDisenador,
        String archivoMuestraUrl,
        EstadoDiseno estadoDiseno,
        OffsetDateTime fechaAsignacion,
        OffsetDateTime fechaTrabajo,
        OffsetDateTime fechaAprobacion,
        BigDecimal tiempoRespuestaHoras,
        Integer revisiones,
        String observacionesCliente,
        EstadoPedido estadoPedido,
        /** V21: referencias escritas por el asesor. */
        String pautasTexto,
        /** V21: ultima muestra como imagen (null si no hay) y su version (0 = ninguna). */
        Integer idArchivoMuestra,
        int versionMuestra,
        /** V21: cuantas imagenes de referencia tienen las pautas. */
        long imagenesPauta
) {
    /** Hay algo que mostrar al cliente (imagen o link de antes). */
    public boolean tieneMuestra() {
        return idArchivoMuestra != null || archivoMuestraUrl != null;
    }
}
