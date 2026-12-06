package com.creconf.backend.dto;

import com.creconf.backend.entity.TipoMovimiento;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/** Un movimiento; saldo = existencias del insumo justo despues de este movimiento. */
public record MovimientoResponse(
        Integer idMovimiento,
        Integer idInsumo,
        String nombreInsumo,
        TipoMovimiento tipo,
        BigDecimal cantidad,
        BigDecimal saldo,
        String observaciones,
        OffsetDateTime fechaHora,
        String nombreUsuario,
        Integer idCompra,
        String nroHojaPedido
) {
}
