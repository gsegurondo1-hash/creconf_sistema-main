package com.creconf.backend.service.impl;

import com.creconf.backend.dto.ReportesDto.*;
import com.creconf.backend.entity.EstadoPedido;
import com.creconf.backend.service.ReporteService;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Consultas del panel gerencial sobre las vistas y funciones de la BD.
 * Se usa JdbcTemplate (SQL directo) porque son lecturas agregadas que no
 * corresponden a una entidad.
 */
@Service
@Validated
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ReporteServiceImpl implements ReporteService {

    private final JdbcTemplate jdbc;
    private final Clock clock;

    @Override
    public Dashboard dashboard() {
        LocalDate hoy = LocalDate.now(clock);

        Map<EstadoPedido, Long> porEstado = new EnumMap<>(EstadoPedido.class);
        for (EstadoPedido e : EstadoPedido.values()) {
            porEstado.put(e, 0L);
        }
        jdbc.query("SELECT estado_pedido::text AS estado, total FROM vista_pedidos_por_estado",
                rs -> { porEstado.put(EstadoPedido.desde(rs.getString("estado")), rs.getLong("total")); });

        String mes = hoy.format(DateTimeFormatter.ofPattern("yyyy-MM"));
        VentaMensual delMes = ventasMensuales(hoy.getYear()).stream()
                .filter(v -> v.mes().equals(mes)).findFirst()
                .orElse(new VentaMensual(mes, 0, 0, BigDecimal.ZERO, BigDecimal.ZERO));

        return new Dashboard(
                porEstado,
                delMes.totalVendido(),
                delMes.totalCobrado(),
                jdbc.queryForObject("SELECT COALESCE(SUM(saldo_pendiente), 0) FROM pedido WHERE confirmado AND estado_pedido <> 'Cancelado'",
                        BigDecimal.class),
                contar("""
                        SELECT COUNT(*) FROM pedido
                        WHERE confirmado AND fecha_entrega_estimada < ? AND estado_pedido NOT IN ('Entregado', 'Cancelado')""", hoy),
                contar("SELECT COUNT(*) FROM vista_pedidos_estancados"),
                contar("SELECT COUNT(*) FROM pago WHERE estado_confirmacion = 'Pendiente'"),
                contar("""
                        SELECT COUNT(*) FROM diseno d JOIN pedido p ON p.id_pedido = d.id_pedido
                        WHERE d.estado_diseno <> 'Aprobado' AND p.estado_pedido <> 'Cancelado'"""),
                contar("SELECT COUNT(*) FROM reposicion WHERE estado IN ('Pendiente', 'En Proceso', 'Rehecho')"),
                contar("SELECT COUNT(*) FROM vista_alertas_inventario"),
                contar("""
                        SELECT COUNT(*) FROM despacho_agenda
                        WHERE estado_despacho <> 'Entregado' AND fecha_programada < ?""",
                        OffsetDateTime.now(clock).plusDays(7)));
    }

    @Override
    public List<RankingAsesor> rankingAsesores() {
        return jdbc.query("SELECT id_empleado, asesor, total_pedidos, total_vendido FROM vista_ranking_asesores",
                (rs, i) -> new RankingAsesor(rs.getInt("id_empleado"), rs.getString("asesor"),
                        rs.getLong("total_pedidos"), rs.getBigDecimal("total_vendido")));
    }

    @Override
    public List<MejorCliente> mejoresClientes(LocalDate desde, LocalDate hasta, int limite) {
        if (hasta.isBefore(desde)) {
            throw new com.creconf.backend.exception.ReglaDeNegocioException(
                    "La fecha final no puede ser anterior a la inicial");
        }
        var zona = clock.getZone();
        return jdbc.query("""
                SELECT c.id_cliente, c.nombre, COUNT(*) AS pedidos, COALESCE(SUM(p.prendas_a_entregar), 0) AS prendas,
                       SUM(p.total_pedido) AS total, MAX(p.fecha_ingreso) AS ultimo
                FROM pedido p JOIN cliente c ON c.id_cliente = p.id_cliente
                WHERE p.confirmado AND p.estado_pedido <> 'Cancelado'
                  AND p.fecha_ingreso >= ? AND p.fecha_ingreso < ?
                GROUP BY c.id_cliente, c.nombre
                ORDER BY total DESC, c.nombre
                LIMIT ?""",
                (rs, i) -> new MejorCliente(rs.getInt("id_cliente"), rs.getString("nombre"), rs.getLong("pedidos"),
                        rs.getLong("prendas"), rs.getBigDecimal("total"),
                        rs.getObject("ultimo", OffsetDateTime.class).atZoneSameInstant(zona).toLocalDate()),
                desde.atStartOfDay(zona).toOffsetDateTime(), hasta.plusDays(1).atStartOfDay(zona).toOffsetDateTime(),
                limite);
    }

    @Override
    public List<VentaMensual> ventasMensuales(int anio) {
        return jdbc.query("SELECT * FROM reporte_ventas_mensuales(?)",
                (rs, i) -> new VentaMensual(rs.getString("mes"), rs.getLong("pedidos"), rs.getLong("prendas"),
                        rs.getBigDecimal("total_vendido"), rs.getBigDecimal("total_cobrado")), anio);
    }

    @Override
    public List<ProduccionPeriodo> produccionPeriodo(LocalDate desde, LocalDate hasta) {
        return jdbc.query("SELECT * FROM reporte_produccion_periodo(?, ?)",
                (rs, i) -> new ProduccionPeriodo(rs.getString("periodo"), rs.getLong("pedidos_terminados"),
                        rs.getLong("prendas_producidas"), rs.getBigDecimal("horas_promedio_por_pedido"),
                        rs.getBigDecimal("horas_por_prenda")), desde, hasta);
    }

    @Override
    public List<RentabilidadProducto> rentabilidadProductos(int anio) {
        return jdbc.query("SELECT * FROM reporte_rentabilidad_producto(?)",
                (rs, i) -> new RentabilidadProducto(rs.getString("producto"), rs.getLong("unidades_vendidas"),
                        rs.getBigDecimal("ingresos_totales"), rs.getBigDecimal("costo_produccion"),
                        rs.getBigDecimal("utilidad"), rs.getBigDecimal("margen_utilidad")), anio);
    }

    @Override
    public List<PedidoEstancado> pedidosEstancados() {
        return jdbc.query("""
                        SELECT id_pedido, nro_hoja, estado_pedido::text AS estado, fecha_ultimo_estado, dias_sin_cambio
                        FROM vista_pedidos_estancados ORDER BY dias_sin_cambio DESC""",
                (rs, i) -> new PedidoEstancado(rs.getInt("id_pedido"), rs.getString("nro_hoja"),
                        EstadoPedido.desde(rs.getString("estado")),
                        rs.getObject("fecha_ultimo_estado", OffsetDateTime.class), rs.getLong("dias_sin_cambio")));
    }

    @Override
    public int migracionesAplicadas() {
        return (int) contar("SELECT COUNT(*) FROM flyway_schema_history WHERE success");
    }

    private long contar(String sql, Object... args) {
        Long n = jdbc.queryForObject(sql, Long.class, args);
        return n == null ? 0 : n;
    }
}
