package com.creconf.frontend.views;

import com.creconf.backend.dto.BitacoraResponse;
import com.creconf.backend.dto.ReportesDto.Dashboard;
import com.creconf.backend.entity.EstadoPedido;
import com.creconf.backend.seguridad.Roles;
import com.creconf.backend.service.BitacoraService;
import com.creconf.backend.service.RecordatorioService;
import com.creconf.backend.dto.Recordatorio;
import com.creconf.backend.service.ListaConfirmadaService;
import com.creconf.frontend.views.listas.ListasView;
import com.creconf.backend.service.ReporteService;
import com.creconf.frontend.seguridad.UsuarioActual;
import com.creconf.frontend.views.administracion.BitacoraView;
import com.creconf.frontend.views.comunes.*;
import com.creconf.frontend.views.despacho.DespachosView;
import com.creconf.frontend.views.diseno.DisenoView;
import com.creconf.frontend.views.inventario.InsumosView;
import com.creconf.frontend.views.produccion.ProduccionView;
import com.creconf.frontend.views.produccion.ReposicionesView;
import com.creconf.frontend.views.reportes.ReportesView;
import com.creconf.frontend.views.ventas.ClientesView;
import com.creconf.frontend.views.ventas.NuevoPedidoView;
import com.creconf.frontend.views.ventas.PagosPorVerificarView;
import com.creconf.frontend.views.ventas.PedidosView;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.QueryParameters;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.server.auth.AccessAnnotationChecker;
import jakarta.annotation.security.PermitAll;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Inicio con el diseño 2026 (Figma, plantilla "Inicio del Administrador"):
 *
 *   encabezado (titulo, fecha y las acciones que el rol puede usar)
 *   indicadores (tarjetas con icono que llevan a su pantalla; cada rol ve los suyos)
 *   dos columnas: a la izquierda los graficos del Administrador; a la derecha los recordatorios
 *   y, para el Administrador, las ultimas acciones de la bitacora.
 *
 * Los recordatorios (Fase 3.9) salen del RecordatorioService, igual que en la campana de la barra
 * superior, y solo aparecen si el rol puede abrir la pantalla a la que llevan (ver {@link Pendientes}).
 */
@Route(value = "", layout = MainLayout.class)
@PageTitle("Inicio | CRECONF")
@PermitAll
public class InicioView extends VerticalLayout {

    private static final Locale ES = Locale.forLanguageTag("es-BO");
    private static final DateTimeFormatter FECHA_LARGA = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM 'de' yyyy", ES);

    /** Indicador del panel (tarjeta con un numero); destino null = no es enlace. */
    private record Indicador(VaadinIcon icono, String titulo, String valor, boolean alerta,
                             Class<? extends Component> destino, QueryParameters parametros) {
        Indicador(VaadinIcon icono, String titulo, String valor, boolean alerta, Class<? extends Component> destino) {
            this(icono, titulo, valor, alerta, destino, QueryParameters.empty());
        }
    }

    private final AccessAnnotationChecker permisos;

    public InicioView(ReporteService reportes, BitacoraService bitacora, UsuarioActual usuarioActual, Clock reloj,
                      AccessAnnotationChecker permisos, ListaConfirmadaService listas,
                      RecordatorioService recordatorios) {
        this.permisos = permisos;
        setPadding(true);
        setSpacing(true);
        addClassName("pantalla-inicio");

        Dashboard d = reportes.dashboard();
        LocalDate hoy = LocalDate.now(reloj);
        add(encabezado(usuarioActual, hoy));

        boolean admin = usuarioActual.esAdministrador();
        if (admin) {
            Span conexion = new Span("● Conectado a PostgreSQL · " + reportes.migracionesAplicadas() + " migraciones aplicadas");
            conexion.addClassName("estado-conexion");
            add(conexion);
        }
        long listasPorCargar = permisos.hasAccess(ListasView.class) ? listas.porCargar().size() : 0;
        add(tarjetas(admin ? tarjetasAdmin(d) : tarjetasDelRol(usuarioActual, d, listasPorCargar)));

        Div derecha = new Div(panelRecordatorios(Pendientes.visibles(recordatorios, permisos, usuarioActual)));
        derecha.addClassName("inicio-lateral");
        if (!admin) {
            add(derecha, Ui.ayuda("Usa el menú para ir a las pantallas de tu área."));
            return;
        }

        int anio = hoy.getYear();
        Div izquierda = new Div(
                panel("Ventas y cobros " + anio, ReportesView.graficoVentas(reportes.ventasMensuales(anio))),
                panel("Pedidos por estado", Barras.horizontales(Arrays.stream(EstadoPedido.values())
                        .map(e -> new Barras.Fila(e.getValorBd(), BigDecimal.valueOf(d.pedidosPorEstado().getOrDefault(e, 0L)),
                                Estados.tono(e)))
                        .toList(), v -> v.toPlainString())));
        izquierda.addClassName("inicio-principal");
        Div columnas = new Div(izquierda, derecha);
        columnas.addClassName("inicio-columnas");
        add(columnas, panel("Últimas acciones", ultimasAcciones(bitacora)));
    }

    // ------------------------------------------------------------------ encabezado

    private Component encabezado(UsuarioActual usuarioActual, LocalDate hoy) {
        H2 titulo = new H2("Inicio");
        titulo.addClassName("titulo-pantalla");
        String fecha = FECHA_LARGA.format(hoy);
        Span subtitulo = new Span(Character.toUpperCase(fecha.charAt(0)) + fecha.substring(1)
                + " · Hola, " + usuarioActual.nombre());
        subtitulo.addClassName("texto-ayuda");
        Div textos = new Div(titulo, subtitulo);
        textos.addClassName("inicio-titulos");

        Div acciones = new Div();
        acciones.addClassName("inicio-acciones");
        if (permisos.hasAccess(ReportesView.class)) {
            Button reportes = Ui.secundario("Ver reportes", VaadinIcon.BAR_CHART,
                    e -> e.getSource().getUI().ifPresent(ui -> ui.navigate(ReportesView.class)));
            acciones.add(reportes);
        }
        if (permisos.hasAccess(NuevoPedidoView.class)) {
            acciones.add(Ui.primario("Nuevo pedido", VaadinIcon.PLUS,
                    e -> e.getSource().getUI().ifPresent(ui -> ui.navigate(NuevoPedidoView.class))));
        }
        Div encabezado = new Div(textos, acciones);
        encabezado.addClassName("inicio-encabezado");
        return encabezado;
    }

    // ------------------------------------------------------------------ indicadores

    private static List<Indicador> tarjetasAdmin(Dashboard d) {
        return List.of(
                new Indicador(VaadinIcon.CART, "Vendido este mes", Formatos.bs(d.ventasMes()), false, ReportesView.class),
                new Indicador(VaadinIcon.CASH, "Cobrado este mes", Formatos.bs(d.cobradoMes()), false, ReportesView.class),
                new Indicador(VaadinIcon.WALLET, "Saldo por cobrar", Formatos.bs(d.saldoPorCobrar()), false, PedidosView.class),
                new Indicador(VaadinIcon.CLOCK, "Pedidos atrasados", String.valueOf(d.pedidosAtrasados()), d.pedidosAtrasados() > 0,
                        PedidosView.class, QueryParameters.simple(Map.of("atrasados", "1"))),
                new Indicador(VaadinIcon.HOURGLASS, "Pedidos estancados (+3 días)", String.valueOf(d.pedidosEstancados()), d.pedidosEstancados() > 0, ReportesView.class),
                new Indicador(VaadinIcon.QRCODE, "Pagos QR por verificar", String.valueOf(d.pagosPorVerificar()), d.pagosPorVerificar() > 0, PagosPorVerificarView.class),
                new Indicador(VaadinIcon.PAINTBRUSH, "Diseños pendientes", String.valueOf(d.disenosPendientes()), false, DisenoView.class),
                new Indicador(VaadinIcon.WRENCH, "Reposiciones abiertas", String.valueOf(d.reposicionesAbiertas()), d.reposicionesAbiertas() > 0, ReposicionesView.class),
                new Indicador(VaadinIcon.STOCK, "Insumos en alerta", String.valueOf(d.insumosEnAlerta()), d.insumosEnAlerta() > 0, InsumosView.class),
                new Indicador(VaadinIcon.TRUCK, "Entregas próximos 7 días", String.valueOf(d.despachosProximos7Dias()), false, DespachosView.class));
    }

    /** Lo que le importa a cada area. */
    private static List<Indicador> tarjetasDelRol(UsuarioActual u, Dashboard d, long listasPorCargar) {
        List<Indicador> t = new ArrayList<>();
        long enProduccion = d.pedidosPorEstado().getOrDefault(EstadoPedido.EN_PRODUCCION, 0L);
        long porCortar = d.pedidosPorEstado().getOrDefault(EstadoPedido.COORDINANDO_LISTA, 0L);
        long listos = d.pedidosPorEstado().getOrDefault(EstadoPedido.LISTO_PARA_DESPACHO, 0L);
        if (u.tieneRol(Roles.ASESOR)) {
            t.add(new Indicador(VaadinIcon.QRCODE, "Pagos QR por verificar", String.valueOf(d.pagosPorVerificar()), d.pagosPorVerificar() > 0, PagosPorVerificarView.class));
            t.add(new Indicador(VaadinIcon.CLOCK, "Pedidos atrasados", String.valueOf(d.pedidosAtrasados()), d.pedidosAtrasados() > 0,
                    PedidosView.class, QueryParameters.simple(Map.of("atrasados", "1"))));
            t.add(new Indicador(VaadinIcon.WALLET, "Saldo por cobrar", Formatos.bs(d.saldoPorCobrar()), false, PedidosView.class));
            t.add(new Indicador(VaadinIcon.PAINTBRUSH, "Diseños pendientes", String.valueOf(d.disenosPendientes()), false, DisenoView.class));
        }
        if (u.tieneRol(Roles.DISENADOR)) {
            t.add(new Indicador(VaadinIcon.PAINTBRUSH, "Diseños pendientes", String.valueOf(d.disenosPendientes()), false, DisenoView.class));
        }
        if (u.tieneRol(Roles.PRODUCCION)) {
            t.add(new Indicador(VaadinIcon.SCISSORS, "Pedidos por cortar", String.valueOf(porCortar), false, ProduccionView.class));
            t.add(new Indicador(VaadinIcon.COGS, "Pedidos en producción", String.valueOf(enProduccion), false, ProduccionView.class));
            t.add(new Indicador(VaadinIcon.WRENCH, "Reposiciones abiertas", String.valueOf(d.reposicionesAbiertas()), d.reposicionesAbiertas() > 0, ReposicionesView.class));
        }
        if (u.tieneRol(Roles.ALMACEN)) {
            t.add(new Indicador(VaadinIcon.STOCK, "Insumos en alerta", String.valueOf(d.insumosEnAlerta()), d.insumosEnAlerta() > 0, InsumosView.class));
            t.add(new Indicador(VaadinIcon.PACKAGE, "Listos para despacho", String.valueOf(listos), false, DespachosView.class));
            t.add(new Indicador(VaadinIcon.TRUCK, "Entregas próximos 7 días", String.valueOf(d.despachosProximos7Dias()), false, DespachosView.class));
        }
        if (u.tieneRol(Roles.COORDINADOR_LISTAS)) {
            t.add(new Indicador(VaadinIcon.TABLE, "Listas por cargar", String.valueOf(listasPorCargar), listasPorCargar > 0, ListasView.class));
            t.add(new Indicador(VaadinIcon.SCISSORS, "En Coordinando Lista", String.valueOf(porCortar), false, ListasView.class));
            t.add(new Indicador(VaadinIcon.COGS, "Pedidos en producción", String.valueOf(enProduccion), false, null));
        }
        return t;
    }

    private Div tarjetas(List<Indicador> lista) {
        Div div = new Div();
        div.addClassName("tarjetas");
        for (Indicador t : lista) {
            Span titulo = new Span(t.icono().create(), new Span(t.titulo()));
            titulo.addClassName("titulo");
            Span valor = new Span(t.valor());
            valor.addClassName("valor");
            Div tarjeta = new Div(titulo, valor);
            tarjeta.addClassName("tarjeta");
            if (t.alerta()) {
                tarjeta.addClassName("alerta");
            }
            if (t.destino() != null) {
                tarjeta.addClassName("enlace");
                tarjeta.getElement().setAttribute("title", "Abrir");
                tarjeta.addClickListener(e -> getUI().ifPresent(ui -> ui.navigate(t.destino(), t.parametros())));
            }
            div.add(tarjeta);
        }
        return div;
    }

    // ------------------------------------------------------------------ recordatorios

    /** Columna "Recordatorios": los mismos pendientes de la campana, urgentes primero. */
    private Div panelRecordatorios(List<Recordatorio> lista) {
        H3 titulo = new H3("Recordatorios");
        Span cuenta = Ui.etiqueta(lista.isEmpty() ? "Al día" : lista.size() + (lista.size() == 1 ? " pendiente" : " pendientes"),
                lista.stream().anyMatch(Recordatorio::urgente) ? Ui.Tono.ERROR : Ui.Tono.NEUTRO);
        Div cabecera = new Div(titulo, cuenta);
        cabecera.addClassName("panel-cabecera");
        Div panel = new Div(cabecera);
        panel.addClassNames("panel", "recordatorios");
        if (lista.isEmpty()) {
            panel.add(Ui.ayuda("No hay pendientes por ahora."));
            return panel;
        }
        lista.forEach(r -> panel.add(Pendientes.fila(r, () -> Pendientes.abrir(r))));
        return panel;
    }

    // ------------------------------------------------------------------ paneles

    private static Div panel(String titulo, Component contenido) {
        Div d = new Div(new H3(titulo), contenido);
        d.addClassName("panel");
        return d;
    }

    private static Component ultimasAcciones(BitacoraService bitacora) {
        Grid<BitacoraResponse> g = new Grid<>();
        g.addColumn(BitacoraView::describir).setHeader("Acción").setFlexGrow(3);
        g.addColumn(b -> b.usuario() == null ? "Sistema (BD)" : b.usuario()).setHeader("Usuario").setFlexGrow(1);
        g.addColumn(b -> Formatos.fechaHora(b.fechaEvento())).setHeader("Fecha").setAutoWidth(true).setFlexGrow(0);
        g.setItems(bitacora.buscar(null, null, null, null, null, PageRequest.of(0, 8)).getContent());
        Ui.lista(g).setAllRowsVisible(true);
        Responsivo.tarjetas(g, b -> new Tarjeta(BitacoraView.describir(b))
                .subtitulo(Formatos.fechaHora(b.fechaEvento()) + " · " + (b.usuario() == null ? "Sistema (BD)" : b.usuario())));
        return g;
    }
}
