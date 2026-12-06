package com.creconf.backend.dto;

import com.creconf.backend.entity.EstadoDespacho;
import com.creconf.backend.entity.EstadoPedido;
import com.creconf.backend.entity.TipoEntrega;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

/**
 * Entrega de un pedido. Fase 3.8: repartidor, hora de salida, guia, quien recibio, constancia,
 * minutos en ruta (salida → entrega, o hasta ahora si sigue en ruta; null si no salio) y retraso
 * (no entregado y ya paso el dia programado o la entrega comprometida del pedido).
 */
public record DespachoResponse(
        Integer idAgenda,
        Integer idPedido,
        String nroHoja,
        String nombreCliente,
        String telefonoCliente,
        TipoEntrega tipoEntrega,
        String empresaTransporte,
        String ciudadDestino,
        String direccionDestino,
        OffsetDateTime fechaProgramada,
        String semanaAgenda,
        String diaSemana,
        EstadoDespacho estadoDespacho,
        OffsetDateTime fechaEntregado,
        String observacionesFinales,
        String registradoPor,
        BigDecimal saldoPendientePedido,
        EstadoPedido estadoPedido,
        String repartidor,
        OffsetDateTime fechaSalida,
        String nroGuia,
        String recibidoPor,
        String documentoRecibe,
        String entregadoPor,
        String nroConstancia,
        Long minutosEnRuta,
        boolean conRetraso,
        long diasDeRetraso,
        LocalDate entregaComprometida,
        Integer prendas
) {

    public boolean entregado() {
        return estadoDespacho == EstadoDespacho.ENTREGADO;
    }

    public boolean enRuta() {
        return estadoDespacho == EstadoDespacho.EN_TRANSITO;
    }
}
