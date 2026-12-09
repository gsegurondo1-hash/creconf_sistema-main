package com.creconf.backend.dto;

import com.creconf.backend.entity.EstadoPedido;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Map;

/** Respuestas de ReporteService (panel gerencial). */
public final class ReportesDto {

    private ReportesDto() {
    }

    /**
     * Indicadores del panel gerencial.
     * ventasMes / cobradoMes: mes en curso. saldoPorCobrar: pedidos vivos.
     */
    public record Dashboard(
            Map<EstadoPedido, Long> pedidosPorEstado,
            BigDecimal ventasMes,
            BigDecimal cobradoMes,
            BigDecimal saldoPorCobrar,
            long pedidosAtrasados,
            long pedidosEstancados,
            long pagosPorVerificar,
            long disenosPendientes,
            long reposicionesAbiertas,
            long insumosEnAlerta,
            long despachosProximos7Dias
    ) {
    }

    public record RankingAsesor(Integer idEmpleado, String asesor, long totalPedidos, BigDecimal totalVendido) {
    }

    /** CU33: cliente con lo comprado en el periodo (pedidos confirmados y no cancelados). */
    public record MejorCliente(Integer idCliente, String cliente, long pedidos, long prendas, BigDecimal totalComprado,
                               java.time.LocalDate ultimoPedido) {
    }

    public record VentaMensual(String mes, long pedidos, long prendas, BigDecimal totalVendido, BigDecimal totalCobrado) {
    }

    public record ProduccionPeriodo(String periodo, long pedidosTerminados, long prendasProducidas,
                                    BigDecimal horasPromedioPorPedido, BigDecimal horasPorPrenda) {
    }

    public record RentabilidadProducto(String producto, long unidadesVendidas, BigDecimal ingresos,
                                       BigDecimal costoProduccion, BigDecimal utilidad, BigDecimal margenPorcentaje) {
    }

    public record PedidoEstancado(Integer idPedido, String nroHoja, EstadoPedido estadoPedido,
                                  OffsetDateTime fechaUltimoEstado, long diasSinCambio) {
    }
}
