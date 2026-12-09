package com.creconf.frontend.views.reportes;

import com.creconf.backend.dto.ReportesDto.*;
import com.creconf.backend.dto.Exportacion.Columna;
import com.creconf.backend.dto.Exportacion.Tabla;
import com.creconf.backend.seguridad.Roles;
import com.creconf.backend.service.ExportacionService;
import com.creconf.backend.service.ReporteService;
import com.creconf.frontend.seguridad.UsuarioActual;
import com.creconf.frontend.views.Formatos;
import com.creconf.frontend.views.MainLayout;
import com.creconf.frontend.views.comunes.*;
import com.creconf.frontend.views.ventas.PedidoDetalleView;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.tabs.TabSheet;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouteParameters;
import jakarta.annotation.security.RolesAllowed;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.IntStream;

/**
 * CU29 Reportes: ranking de asesores, ventas vs cobros por mes, produccion
 * del periodo, rentabilidad por producto y pedidos estancados. Los calculos
 * los hacen las funciones de reporte de la BD (ReporteService).
 */
@Route(value = "reportes", layout = MainLayout.class)
@PageTitle("Reportes | CRECONF")
@RolesAllowed({Roles.ADMINISTRADOR})
public class ReportesView extends VerticalLayout {

    static final List<String> MESES = List.of("Ene", "Feb", "Mar", "Abr", "May", "Jun", "Jul", "Ago", "Sep", "Oct", "Nov", "Dic");

    private final ReporteService reportes;
    private final Clock reloj;
    private final ExportacionService exportacion;
    private final UsuarioActual usuario;

    public ReportesView(ReporteService reportes, Clock reloj, ExportacionService exportacion, UsuarioActual usuario) {
        this.reportes = reportes;
        this.reloj = reloj;
        this.exportacion = exportacion;
        this.usuario = usuario;
        setSizeFull();

        TabSheet pestanas = new TabSheet();
        pestanas.setSizeFull();
        pestanas.add("Ranking de asesores", ranking());
        pestanas.add("Ventas por mes", ventas());
        pestanas.add("Producción del período", produccion());
        pestanas.add("Rentabilidad por producto", rentabilidad());
        pestanas.add("Pedidos estancados", estancados());
        pestanas.add("Mejores clientes", mejoresClientes());
        add(Ui.encabezado("Reportes"), pestanas);
    }

    private Component ranking() {
        List<RankingAsesor> filas = reportes.rankingAsesores();
        Grid<RankingAsesor> g = new Grid<>();
        g.addColumn(r -> filas.indexOf(r) + 1).setHeader("#").setAutoWidth(true).setFlexGrow(0);
        g.addColumn(RankingAsesor::asesor).setHeader("Asesor").setFlexGrow(1);
        g.addColumn(RankingAsesor::totalPedidos).setHeader("Pedidos").setAutoWidth(true).setFlexGrow(0);
        g.addColumn(r -> Formatos.bs(r.totalVendido())).setHeader("Total vendido").setAutoWidth(true).setFlexGrow(0);
        g.setItems(filas);
        Ui.lista(g).setAllRowsVisible(true);
        Responsivo.tarjetas(g, r -> new Tarjeta((filas.indexOf(r) + 1) + ". " + r.asesor())
                .dato("Pedidos", String.valueOf(r.totalPedidos()))
                .dato("Total vendido", Formatos.bs(r.totalVendido())));
        Component descargas = descargas(() -> {
            List<RankingAsesor> datos = reportes.rankingAsesores();
            return new Tabla("Ranking de asesores", "Sin pedidos cancelados",
                    List.of(Columna.entero("#"), Columna.texto("Asesor"), Columna.entero("Pedidos"), Columna.dinero("Total vendido")),
                    IntStream.range(0, datos.size()).mapToObj(i -> java.util.Arrays.<Object>asList(i + 1, datos.get(i).asesor(),
                            datos.get(i).totalPedidos(), datos.get(i).totalVendido())).toList());
        });
        return new VerticalLayout(Ui.filaCampos(Ui.ayuda("Sin pedidos cancelados."), descargas),
                Barras.horizontales(filas.stream().map(r -> new Barras.Fila(r.asesor(), r.totalVendido(), Ui.Tono.INFO)).toList(),
                        Formatos::bs), g);
    }

    private Component ventas() {
        Select<Integer> anio = selectorAnio();
        VerticalLayout contenido = new VerticalLayout();
        contenido.setPadding(false);
        Runnable cargar = () -> {
            List<VentaMensual> meses = reportes.ventasMensuales(anio.getValue());
            contenido.removeAll();
            contenido.add(graficoVentas(meses));
            Grid<VentaMensual> g = new Grid<>();
            g.addColumn(v -> nombreMes(v.mes())).setHeader("Mes").setAutoWidth(true).setFlexGrow(0);
            g.addColumn(VentaMensual::pedidos).setHeader("Pedidos").setAutoWidth(true).setFlexGrow(0);
            g.addColumn(VentaMensual::prendas).setHeader("Prendas").setAutoWidth(true).setFlexGrow(0);
            g.addColumn(v -> Formatos.bs(v.totalVendido())).setHeader("Vendido").setFlexGrow(1);
            g.addColumn(v -> Formatos.bs(v.totalCobrado())).setHeader("Cobrado").setFlexGrow(1);
            g.setItems(meses);
            Ui.lista(g).setAllRowsVisible(true);
            Responsivo.tarjetas(g, v -> new Tarjeta(nombreMes(v.mes()))
                    .dato("Pedidos", String.valueOf(v.pedidos()))
                    .dato("Prendas", String.valueOf(v.prendas()))
                    .dato("Vendido", Formatos.bs(v.totalVendido()))
                    .dato("Cobrado", Formatos.bs(v.totalCobrado())));
            contenido.add(g);
        };
        anio.addValueChangeListener(e -> cargar.run());
        cargar.run();
        Component descargas = descargas(() -> new Tabla("Ventas por mes " + anio.getValue(), "Vendido = pedidos confirmados; cobrado = pagos verificados",
                List.of(Columna.texto("Mes"), Columna.entero("Pedidos"), Columna.entero("Prendas"),
                        Columna.dinero("Vendido"), Columna.dinero("Cobrado")),
                reportes.ventasMensuales(anio.getValue()).stream().map(v -> java.util.Arrays.<Object>asList(v.mes(), v.pedidos(), v.prendas(),
                        cero(v.totalVendido()), cero(v.totalCobrado()))).toList()));
        return new VerticalLayout(Ui.filaCampos(anio, descargas), contenido);
    }

    /** Barras agrupadas vendido/cobrado por mes (tambien en el Inicio). */
    public static Component graficoVentas(List<VentaMensual> meses) {
        return Barras.agrupadas(meses.stream().map(v -> nombreMes(v.mes())).toList(),
                List.of(new Barras.Serie("Vendido", meses.stream().map(VentaMensual::totalVendido).toList(), 1),
                        new Barras.Serie("Cobrado", meses.stream().map(VentaMensual::totalCobrado).toList(), 2)),
                Formatos::bs);
    }

    /** "2026-09" -> "Sep". */
    static String nombreMes(String aaaaMm) {
        try {
            return MESES.get(Integer.parseInt(aaaaMm.substring(5, 7)) - 1);
        } catch (RuntimeException e) {
            return aaaaMm;
        }
    }

    private Component produccion() {
        LocalDate hoy = LocalDate.now(reloj);
        DatePicker desde = Ui.fecha("Desde");
        desde.setValue(hoy.withDayOfMonth(1));
        DatePicker hasta = Ui.fecha("Hasta");
        hasta.setValue(hoy);
        Grid<ProduccionPeriodo> g = new Grid<>();
        g.addColumn(p -> nombreMes(p.periodo()) + " " + p.periodo().substring(0, 4)).setHeader("Mes").setAutoWidth(true).setFlexGrow(0);
        g.addColumn(ProduccionPeriodo::pedidosTerminados).setHeader("Pedidos terminados").setFlexGrow(1);
        g.addColumn(ProduccionPeriodo::prendasProducidas).setHeader("Prendas producidas").setFlexGrow(1);
        g.addColumn(p -> p.horasPromedioPorPedido() + " h").setHeader("Horas promedio por pedido").setFlexGrow(1);
        g.addColumn(p -> p.horasPorPrenda() + " h").setHeader("Horas por prenda").setFlexGrow(1);
        Ui.lista(g).setAllRowsVisible(true);
        Responsivo.tarjetas(g, p -> new Tarjeta(nombreMes(p.periodo()) + " " + p.periodo().substring(0, 4))
                .dato("Pedidos terminados", String.valueOf(p.pedidosTerminados()))
                .dato("Prendas producidas", String.valueOf(p.prendasProducidas()))
                .dato("Horas por pedido", p.horasPromedioPorPedido() + " h")
                .dato("Horas por prenda", p.horasPorPrenda() + " h"));
        g.setEmptyStateText("No se terminaron pedidos en ese período.");
        Runnable cargar = () -> {
            if (desde.getValue() == null || hasta.getValue() == null) {
                return;
            }
            if (hasta.getValue().isBefore(desde.getValue())) {
                hasta.setInvalid(true);
                hasta.setErrorMessage("«Hasta» es anterior a «Desde»");
                return;
            }
            hasta.setInvalid(false);
            g.setItems(reportes.produccionPeriodo(desde.getValue(), hasta.getValue()));
        };
        desde.addValueChangeListener(e -> cargar.run());
        hasta.addValueChangeListener(e -> cargar.run());
        cargar.run();
        Component descargas = descargas(() -> new Tabla("Producción del período",
                "Del " + Formatos.fecha(desde.getValue()) + " al " + Formatos.fecha(hasta.getValue()),
                List.of(Columna.texto("Mes"), Columna.entero("Pedidos terminados"), Columna.entero("Prendas producidas"),
                        Columna.numero("Horas promedio por pedido"), Columna.numero("Horas por prenda")),
                desde.getValue() == null || hasta.getValue() == null || hasta.getValue().isBefore(desde.getValue()) ? List.of()
                        : reportes.produccionPeriodo(desde.getValue(), hasta.getValue()).stream().map(p -> java.util.Arrays.<Object>asList(
                        p.periodo(), p.pedidosTerminados(), p.prendasProducidas(),
                        cero(p.horasPromedioPorPedido()), cero(p.horasPorPrenda()))).toList()));
        return new VerticalLayout(Ui.filaCampos(desde, hasta, descargas),
                Ui.ayuda("Pedidos que completaron la etapa «Terminado» en el rango, agrupados por mes."), g);
    }

    /** CU33 Generar reporte de mejores clientes: ranking por monto comprado en un periodo. */
    private Component mejoresClientes() {
        LocalDate hoy = LocalDate.now(reloj);
        DatePicker desde = Ui.fecha("Desde");
        desde.setValue(hoy.withDayOfYear(1));
        DatePicker hasta = Ui.fecha("Hasta");
        hasta.setValue(hoy);
        Select<Integer> cuantos = new Select<>();
        cuantos.setLabel("Mostrar los");
        cuantos.setItems(5, 10, 20, 50);
        cuantos.setValue(10);
        Grid<MejorCliente> g = new Grid<>();
        @SuppressWarnings("unchecked")
        List<MejorCliente>[] actuales = new List[]{List.of()};
        g.addColumn(c -> actuales[0].indexOf(c) + 1).setHeader("#").setAutoWidth(true).setFlexGrow(0);
        g.addColumn(MejorCliente::cliente).setHeader("Cliente").setFlexGrow(2);
        g.addColumn(MejorCliente::pedidos).setHeader("Pedidos").setAutoWidth(true).setFlexGrow(0);
        g.addColumn(MejorCliente::prendas).setHeader("Prendas").setAutoWidth(true).setFlexGrow(0);
        g.addColumn(c -> Formatos.bs(c.totalComprado())).setHeader("Total comprado").setAutoWidth(true).setFlexGrow(0);
        g.addColumn(c -> Formatos.fecha(c.ultimoPedido())).setHeader("Último pedido").setAutoWidth(true).setFlexGrow(0);
        Ui.lista(g).setAllRowsVisible(true);
        Responsivo.tarjetas(g, c -> new Tarjeta((actuales[0].indexOf(c) + 1) + ". " + c.cliente())
                .dato("Pedidos", String.valueOf(c.pedidos()))
                .dato("Prendas", String.valueOf(c.prendas()))
                .dato("Total comprado", Formatos.bs(c.totalComprado()))
                .dato("Último pedido", Formatos.fecha(c.ultimoPedido())));
        g.setEmptyStateText("No hubo pedidos en ese período.");
        Runnable cargar = () -> {
            if (desde.getValue() == null || hasta.getValue() == null || cuantos.getValue() == null) {
                return;
            }
            if (hasta.getValue().isBefore(desde.getValue())) {
                hasta.setInvalid(true);
                hasta.setErrorMessage("«Hasta» es anterior a «Desde»");
                return;
            }
            hasta.setInvalid(false);
            actuales[0] = reportes.mejoresClientes(desde.getValue(), hasta.getValue(), cuantos.getValue());
            g.setItems(actuales[0]);
        };
        desde.addValueChangeListener(e -> cargar.run());
        hasta.addValueChangeListener(e -> cargar.run());
        cuantos.addValueChangeListener(e -> cargar.run());
        cargar.run();
        Component descargas = descargas(() -> {
            List<MejorCliente> datos = desde.getValue() == null || hasta.getValue() == null || cuantos.getValue() == null
                    || hasta.getValue().isBefore(desde.getValue()) ? List.of()
                    : reportes.mejoresClientes(desde.getValue(), hasta.getValue(), cuantos.getValue());
            return new Tabla("Mejores clientes",
                    "Del " + Formatos.fecha(desde.getValue()) + " al " + Formatos.fecha(hasta.getValue())
                            + " · pedidos confirmados, sin cancelados",
                    List.of(Columna.entero("#"), Columna.texto("Cliente"), Columna.entero("Pedidos"),
                            Columna.entero("Prendas"), Columna.dinero("Total comprado"), Columna.fecha("Último pedido")),
                    IntStream.range(0, datos.size()).mapToObj(i -> java.util.Arrays.<Object>asList(i + 1,
                            datos.get(i).cliente(), datos.get(i).pedidos(), datos.get(i).prendas(),
                            datos.get(i).totalComprado(), datos.get(i).ultimoPedido())).toList());
        });
        return new VerticalLayout(Ui.filaCampos(desde, hasta, cuantos, descargas),
                Ui.ayuda("Clientes que más compraron en el período, de mayor a menor monto. "
                        + "Cuentan los pedidos confirmados que no están cancelados."), g);
    }

    private Component rentabilidad() {
        Select<Integer> anio = selectorAnio();
        Grid<RentabilidadProducto> g = new Grid<>();
        g.addColumn(RentabilidadProducto::producto).setHeader("Producto").setFlexGrow(2);
        g.addColumn(RentabilidadProducto::unidadesVendidas).setHeader("Unidades").setAutoWidth(true).setFlexGrow(0);
        g.addColumn(r -> Formatos.bs(r.ingresos())).setHeader("Ingresos").setAutoWidth(true).setFlexGrow(0);
        g.addColumn(r -> Formatos.bs(r.costoProduccion())).setHeader("Costo de producción").setAutoWidth(true).setFlexGrow(0);
        g.addColumn(r -> Formatos.bs(r.utilidad())).setHeader("Utilidad").setAutoWidth(true).setFlexGrow(0);
        g.addComponentColumn(ReportesView::margen).setHeader("Margen").setAutoWidth(true).setFlexGrow(0);
        Ui.lista(g).setAllRowsVisible(true);
        Responsivo.tarjetas(g, r -> new Tarjeta(r.producto())
                .etiquetas(margen(r))
                .dato("Unidades", String.valueOf(r.unidadesVendidas()))
                .dato("Ingresos", Formatos.bs(r.ingresos()))
                .dato("Costo de producción", Formatos.bs(r.costoProduccion()))
                .dato("Utilidad", Formatos.bs(r.utilidad())));
        g.setEmptyStateText("Sin ventas en ese año.");
        anio.addValueChangeListener(e -> g.setItems(reportes.rentabilidadProductos(e.getValue())));
        g.setItems(reportes.rentabilidadProductos(anio.getValue()));
        Component descargas = descargas(() -> new Tabla("Rentabilidad por producto " + anio.getValue(),
                "Costo = ficha técnica × costo promedio de compra (cero si falta la ficha o las compras)",
                List.of(Columna.texto("Producto"), Columna.entero("Unidades"), Columna.dinero("Ingresos"),
                        Columna.dinero("Costo de producción"), Columna.dinero("Utilidad"), Columna.porcentaje("Margen %")),
                reportes.rentabilidadProductos(anio.getValue()).stream().map(r -> java.util.Arrays.<Object>asList(
                        r.producto(), r.unidadesVendidas(), r.ingresos(), r.costoProduccion(), r.utilidad(),
                        r.margenPorcentaje())).toList()));
        return new VerticalLayout(Ui.filaCampos(anio, descargas),
                Ui.ayuda("Costo de producción = material de la ficha técnica × costo promedio de compra de cada insumo. "
                        + "Si el producto no tiene ficha técnica, o sus insumos todavía no tienen compras registradas, "
                        + "ese costo sale en cero y el margen se ve más alto de lo real."), g);
    }

    private Component estancados() {
        Grid<PedidoEstancado> g = new Grid<>();
        g.addComponentColumn(this::enlacePedido).setHeader("Pedido").setAutoWidth(true).setFlexGrow(0);
        g.addComponentColumn(p -> Estados.pedido(p.estadoPedido())).setHeader("Estado").setAutoWidth(true).setFlexGrow(0);
        g.addColumn(p -> Formatos.fechaHora(p.fechaUltimoEstado())).setHeader("Último cambio").setFlexGrow(1);
        g.addComponentColumn(p -> Ui.etiqueta(p.diasSinCambio() + " días", Ui.Tono.ALERTA)).setHeader("Sin cambios").setAutoWidth(true).setFlexGrow(0);
        g.setItems(reportes.pedidosEstancados());
        Ui.lista(g).setAllRowsVisible(true);
        Responsivo.tarjetas(g, p -> new Tarjeta(enlacePedido(p))
                .etiquetas(Estados.pedido(p.estadoPedido()), Ui.etiqueta(p.diasSinCambio() + " días", Ui.Tono.ALERTA))
                .dato("Último cambio", Formatos.fechaHora(p.fechaUltimoEstado())));
        g.setEmptyStateText("Ningún pedido lleva más de 3 días sin cambiar de estado.");
        Component descargas = descargas(() -> new Tabla("Pedidos estancados", "Sin cambio de estado hace más de 3 días",
                List.of(Columna.texto("Pedido"), Columna.texto("Estado"), Columna.fechaHora("Último cambio"), Columna.entero("Días sin cambio")),
                reportes.pedidosEstancados().stream().map(p -> java.util.Arrays.<Object>asList(p.nroHoja(),
                        p.estadoPedido().getValorBd(), p.fechaUltimoEstado(), p.diasSinCambio())).toList()));
        return new VerticalLayout(Ui.filaCampos(Ui.ayuda("Pedidos vivos que no cambian de estado hace más de 3 días."), descargas), g);
    }

    private Component descargas(java.util.function.Supplier<Tabla> tabla) {
        return Descargas.botones(exportacion, usuario, tabla);
    }

    private static BigDecimal cero(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }

    private Button enlacePedido(PedidoEstancado p) {
        Button b = new Button(p.nroHoja(), e -> getUI().ifPresent(ui -> ui.navigate(PedidoDetalleView.class,
                new RouteParameters("id", String.valueOf(p.idPedido())))));
        b.addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE);
        return b;
    }

    private static Component margen(RentabilidadProducto r) {
        return Ui.etiqueta(r.margenPorcentaje() == null ? "—" : r.margenPorcentaje() + " %",
                r.margenPorcentaje() == null ? Ui.Tono.APAGADO
                        : r.margenPorcentaje().compareTo(BigDecimal.ZERO) < 0 ? Ui.Tono.ERROR : Ui.Tono.EXITO);
    }

    private Select<Integer> selectorAnio() {
        int actual = LocalDate.now(reloj).getYear();
        Select<Integer> s = new Select<>();
        s.setLabel("Año");
        s.setItems(IntStream.rangeClosed(actual - 3, actual).boxed().sorted((a, b) -> b - a).toList());
        s.setValue(actual);
        return s;
    }
}
