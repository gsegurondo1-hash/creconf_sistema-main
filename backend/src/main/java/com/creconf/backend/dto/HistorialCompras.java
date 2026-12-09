package com.creconf.backend.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** CU30: historial de compras a un proveedor en un periodo, con el total comprado en bolivianos. */
public record HistorialCompras(Integer idProveedor, String proveedor, LocalDate desde, LocalDate hasta,
                               List<CompraResponse> compras, BigDecimal totalBolivianos) {
}
