package com.creconf.backend.service.impl;

import com.creconf.backend.dto.ClienteResponse;
import com.creconf.backend.dto.Despachos;
import com.creconf.backend.dto.Recordatorio;
import com.creconf.backend.dto.Salidas;
import com.creconf.backend.dto.Taller;
import com.creconf.backend.service.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Junta los pendientes de hoy. Son conteos (SQL directo con JdbcTemplate, como los reportes) mas los
 * conteos que ya calculan otros servicios (salidas, despacho, taller, cumpleaños), para que la regla
 * de cada uno viva en un solo lugar. Las fechas salen del Clock.
 */
@Service
@Validated
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RecordatorioServiceImpl implements RecordatorioService {

    private final JdbcTemplate jdbc;
    private final ClienteService clientes;
    private final SalidaTallerService salidas;
    private final DespachoService despachos;
    private final TallerService taller;
    private final Clock clock;

    @Override
    public List<Recordatorio> pendientes(Integer idUsuario, boolean soloLoSuyo) {
        LocalDate hoy = LocalDate.now(clock);
        OffsetDateTime ahora = OffsetDateTime.now(clock);
        List<Recordatorio> r = new ArrayList<>();

        // ---- ventas
        agregar(r, Recordatorio.PAGOS_QR, contar("SELECT COUNT(*) FROM pago WHERE estado_confirmacion = 'Pendiente'"),
                "pago QR por verificar", "pagos QR por verificar", "Revisa el comprobante y confírmalo",
                "pagos-por-verificar", false);
        long muestras = soloLoSuyo
                ? contar("""
                        SELECT COUNT(*) FROM diseno d JOIN pedido p ON p.id_pedido = d.id_pedido
                        JOIN empleado e ON e.id_empleado = p.id_asesor
                        WHERE d.estado_diseno = 'En Proceso' AND p.estado_pedido <> 'Cancelado'
                          AND (d.id_archivo_muestra IS NOT NULL OR d.archivo_muestra_url IS NOT NULL)
                          AND e.id_usuario = ?""", idUsuario)
                : contar("""
                        SELECT COUNT(*) FROM diseno d JOIN pedido p ON p.id_pedido = d.id_pedido
                        WHERE d.estado_diseno = 'En Proceso' AND p.estado_pedido <> 'Cancelado'
                          AND (d.id_archivo_muestra IS NOT NULL OR d.archivo_muestra_url IS NOT NULL)""");
        agregar(r, Recordatorio.MUESTRAS, muestras, "muestra de diseño por coordinar", "muestras de diseño por coordinar",
                "Muéstrala al cliente y registra si la aprueba o pide cambios", "diseno", false);
        List<ClienteResponse> cumplen = clientes.cumpleanosDeHoy();
        if (!cumplen.isEmpty()) {
            String nombres = String.join(", ", cumplen.stream().limit(3).map(ClienteResponse::nombre).toList())
                    + (cumplen.size() > 3 ? " y " + (cumplen.size() - 3) + " más" : "");
            r.add(new Recordatorio(Recordatorio.CUMPLEANOS, "Cumpleaños de hoy: " + cumplen.size()
                    + (cumplen.size() == 1 ? " cliente" : " clientes"), nombres, cumplen.size(), "clientes?cumple=hoy", false));
        }

        // ---- diseño y listas
        String disenos = """
                SELECT COUNT(*) FROM diseno d JOIN pedido p ON p.id_pedido = d.id_pedido
                JOIN empleado e ON e.id_empleado = d.id_disenador
                WHERE d.estado_diseno IN ('Pendiente', 'Rechazado') AND p.estado_pedido <> 'Cancelado'""";
        agregar(r, Recordatorio.DISENOS, soloLoSuyo ? contar(disenos + " AND e.id_usuario = ?", idUsuario) : contar(disenos),
                "diseño por trabajar", "diseños por trabajar", "Pendientes de iniciar o con cambios pedidos", "diseno", false);
        agregar(r, Recordatorio.LISTAS, contar("""
                        SELECT COUNT(*) FROM pedido p WHERE p.estado_pedido = 'Coordinando Lista'
                          AND NOT EXISTS (SELECT 1 FROM lista_confirmada l WHERE l.id_pedido = p.id_pedido)"""),
                "lista pendiente de cargar", "listas pendientes de cargar",
                "Pedidos en «Coordinando Lista» sin su lista confirmada", "listas", false);
        String prospectos = """
                SELECT COUNT(*) FROM pedido p JOIN empleado e ON e.id_empleado = p.id_asesor
                WHERE NOT p.confirmado AND p.estado_pedido = 'Diseño Aprobado'""";
        agregar(r, Recordatorio.PROSPECTOS,
                soloLoSuyo ? contar(prospectos + " AND e.id_usuario = ?", idUsuario) : contar(prospectos),
                "prospecto por confirmar", "prospectos por confirmar",
                "El cliente aprobó el diseño: confírmalo como pedido", "prospectos", false);

        // ---- taller
        Salidas.Conteo s = salidas.conteo();
        if (s.vencidas() + s.venceHoy() > 0) {
            String detalle = (s.vencidas() > 0 ? s.vencidas() + (s.vencidas() == 1 ? " vencida" : " vencidas") : "")
                    + (s.vencidas() > 0 && s.venceHoy() > 0 ? " · " : "")
                    + (s.venceHoy() > 0 ? s.venceHoy() + (s.venceHoy() == 1 ? " vence hoy" : " vencen hoy") : "");
            long n = s.vencidas() + s.venceHoy();
            r.add(new Recordatorio(Recordatorio.TALLAJES, n + (n == 1 ? " tallaje o muestra por volver" : " tallajes o muestras por volver"),
                    detalle + ": pide la devolución", n, "salidas", s.vencidas() > 0));
        }
        Taller.Tablero t = taller.tablero();
        long demorados = t.areas().stream().flatMap(c -> c.adentro().stream()).filter(Taller.PedidoTaller::demorado).count();
        agregar(r, Recordatorio.META_AREA, demorados, "pedido pasó la meta de su área", "pedidos pasaron la meta de su área",
                "Revisa el tablero del taller", "produccion", true);
        agregar(r, Recordatorio.LISTOS_ATC, t.listosParaAtc().size(), "pedido listo para bajar a ATC",
                "pedidos listos para bajar a ATC", "Verifica que estén completos y bájalos", "produccion", false);
        agregar(r, Recordatorio.REPOSICIONES, contar("SELECT COUNT(*) FROM reposicion WHERE estado IN ('Pendiente', 'En Proceso', 'Rehecho')"),
                "reposición abierta", "reposiciones abiertas", "Prendas por rehacer", "reposiciones", false);

        // ---- despacho
        Despachos.Conteo d = despachos.conteo();
        agregar(r, Recordatorio.SIN_RECOGER, d.de(Despachos.Vista.SIN_RECOGER), "pedido listo sin recoger",
                "pedidos listos sin recoger", "Retiro en oficina: avisa al cliente", "despachos?vista=SIN_RECOGER", false);
        agregar(r, Recordatorio.POR_PROGRAMAR, d.porProgramar(), "pedido listo sin entrega programada",
                "pedidos listos sin entrega programada", "Coordina con el cliente el delivery, el envío o el recojo",
                "despachos", false);
        agregar(r, Recordatorio.ENTREGA_RETRASO, d.de(Despachos.Vista.CON_RETRASO), "entrega con retraso", "entregas con retraso",
                "Ya pasó el día programado o la entrega comprometida", "despachos?vista=CON_RETRASO", true);
        agregar(r, Recordatorio.ENTREGAS_SEMANA, contar("""
                        SELECT COUNT(*) FROM despacho_agenda
                        WHERE estado_despacho <> 'Entregado' AND fecha_programada >= ? AND fecha_programada < ?""",
                        ahora, ahora.plusDays(7)), "entrega en los próximos 7 días", "entregas en los próximos 7 días",
                "Revisa la agenda de entregas", "despachos", false);

        // ---- pedidos en general
        agregar(r, Recordatorio.ATRASADOS, contar("""
                        SELECT COUNT(*) FROM pedido
                        WHERE confirmado AND fecha_entrega_estimada < ? AND estado_pedido NOT IN ('Entregado', 'Cancelado')""", hoy),
                "pedido atrasado", "pedidos atrasados", "Pasaron su fecha de entrega", "pedidos?atrasados=1", true);
        agregar(r, Recordatorio.ESTANCADOS, contar("""
                        SELECT COUNT(*) FROM pedido
                        WHERE estado_pedido NOT IN ('Entregado', 'Cancelado') AND fecha_ultimo_estado <= ?""",
                        ahora.minusDays(DIAS_SIN_CAMBIO)),
                "pedido sin cambio de estado", "pedidos sin cambio de estado",
                "Más de " + DIAS_SIN_CAMBIO + " días en el mismo estado", "reportes", false);
        agregar(r, Recordatorio.INSUMOS, contar("SELECT COUNT(*) FROM vista_alertas_inventario"),
                "insumo en alerta", "insumos en alerta", "Por debajo del stock mínimo", "insumos", false);

        r.sort(Comparator.comparing((Recordatorio x) -> !x.urgente())); // estable: urgentes primero, resto en su orden
        return r;
    }

    private static void agregar(List<Recordatorio> r, String clave, long cantidad, String singular, String plural,
                                String detalle, String ruta, boolean urgente) {
        if (cantidad > 0) {
            r.add(new Recordatorio(clave, cantidad + " " + (cantidad == 1 ? singular : plural), detalle, cantidad, ruta, urgente));
        }
    }

    private long contar(String sql, Object... args) {
        Long n = jdbc.queryForObject(sql, Long.class, args);
        return n == null ? 0 : n;
    }
}
