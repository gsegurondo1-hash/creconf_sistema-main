package com.creconf.frontend.views.diseno;

import com.creconf.backend.dto.AsignarDisenoRequest;
import com.creconf.backend.dto.DisenoResponse;
import com.creconf.backend.dto.EmpleadoResponse;
import com.creconf.backend.dto.PedidoResumenResponse;
import com.creconf.backend.entity.EstadoDiseno;
import com.creconf.backend.entity.EstadoPedido;
import com.creconf.backend.seguridad.Roles;
import com.creconf.backend.service.DisenoService;
import com.creconf.backend.service.EmpleadoService;
import com.creconf.backend.service.PedidoService;
import com.creconf.frontend.seguridad.UsuarioActual;
import com.creconf.frontend.views.Formatos;
import com.creconf.frontend.views.MainLayout;
import com.creconf.frontend.views.comunes.*;
import com.creconf.frontend.views.ventas.PedidoDetalleView;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.grid.Grid;
import com.creconf.backend.dto.Disenos;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.tabs.TabSheet;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouteParameters;
import jakarta.annotation.security.RolesAllowed;
import org.springframework.data.domain.PageRequest;

import java.time.Clock;
import java.time.LocalDate;
import java.time.Month;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.IntStream;

/**
 * CU19 Gestionar diseños: bandeja (iniciar, cargar muestra, aprobar, rechazar
 * con la observacion del cliente, reasignar) y pedidos que esperan diseñador.
 * El Diseñador ve solo su bandeja; Administrador y Asesor ven todo.
 */
@Route(value = "diseno", layout = MainLayout.class)
@PageTitle("Diseño | CRECONF")
@RolesAllowed({Roles.ADMINISTRADOR, Roles.DISENADOR, Roles.ASESOR})
public class DisenoView extends VerticalLayout {

    private final DisenoService disenos;
    private final PedidoService pedidos;
    private final EmpleadoService empleados;
    private final UsuarioActual usuarioActual;
    private final Clock clock;
    private final Grid<DisenoResponse> bandeja = new Grid<>();
    private final Grid<PedidoResumenResponse> porAsignar = new Grid<>();
    private final TabSheet pestanas = new TabSheet();

    public DisenoView(DisenoService disenos, PedidoService pedidos, EmpleadoService empleados, UsuarioActual usuarioActual,
                      Clock clock) {
        this.clock = clock;
        this.disenos = disenos;
        this.pedidos = pedidos;
        this.empleados = empleados;
        this.usuarioActual = usuarioActual;
        setSizeFull();

        bandeja.addColumn(DisenoResponse::nroDiseno).setHeader("Nº diseño").setAutoWidth(true).setFlexGrow(0);
        bandeja.addComponentColumn(d -> enlacePedido(d.idPedido(), d.nroHoja())).setHeader("Pedido").setAutoWidth(true).setFlexGrow(0);
        bandeja.addColumn(DisenoResponse::nombreCliente).setHeader("Cliente").setFlexGrow(2);
        // en su propia bandeja el diseñador no necesita la columna con su nombre
        bandeja.addColumn(DisenoResponse::nombreDisenador).setHeader("Diseñador").setFlexGrow(1).setVisible(!esDisenador());
        // el estado lleva debajo cuantas veces el cliente pidio cambios (si las hubo)
        bandeja.addComponentColumn(d -> {
            if (d.revisiones() == null || d.revisiones() == 0) {
                return Estados.diseno(d.estadoDiseno());
            }
            Span cambios = new Span(d.revisiones() + (d.revisiones() == 1 ? " cambio pedido" : " cambios pedidos"));
            cambios.addClassName("texto-ayuda");
            Div celda = new Div(Estados.diseno(d.estadoDiseno()), cambios);
            celda.addClassName("celda-apilada");
            return celda;
        }).setHeader("Estado").setAutoWidth(true).setFlexGrow(0);
        bandeja.addComponentColumn(d -> DisenoDialogos.enlaceMuestra(disenos, d)).setHeader("Muestra").setAutoWidth(true).setFlexGrow(0);
        // la fecha basta en la tabla; la hora va en la tarjeta del celular
        var asignado = bandeja.addColumn(d -> d.fechaAsignacion() == null ? "" : Formatos.fecha(d.fechaAsignacion().toLocalDate()))
                .setHeader("Asignado").setAutoWidth(true).setFlexGrow(0);
        Ui.anchoAcciones(bandeja.addComponentColumn(d -> Ui.acciones(acciones(d))).setHeader("Acciones"), 5);
        Ui.lista(bandeja).setSizeFull();
        Responsivo.soloPc(asignado);
        Responsivo.tarjetas(bandeja, d -> new Tarjeta(d.nroDiseno())
                .subtitulo(d.nombreCliente())
                .etiquetas(Estados.diseno(d.estadoDiseno()))
                .dato("Pedido", enlacePedido(d.idPedido(), d.nroHoja()))
                .dato("Diseñador", d.nombreDisenador())
                .dato("Cambios pedidos", String.valueOf(d.revisiones()))
                .dato("Asignado", Formatos.fechaHora(d.fechaAsignacion()))
                .dato("Pautas", indicadorPautas(d))
                .dato("Muestra", d.tieneMuestra() ? DisenoDialogos.enlaceMuestra(disenos, d) : null)
                .nota(d.observacionesCliente() == null ? null : "Observación del cliente: " + d.observacionesCliente())
                .acciones(acciones(d)));
        bandeja.setEmptyStateText("No hay diseños pendientes.");
        bandeja.setTooltipGenerator(d -> d.observacionesCliente() == null ? null
                : "Observación del cliente: " + d.observacionesCliente());

        porAsignar.addComponentColumn(p -> enlacePedido(p.idPedido(), p.nroHoja())).setHeader("Pedido").setAutoWidth(true).setFlexGrow(0);
        porAsignar.addColumn(PedidoResumenResponse::nombreCliente).setHeader("Cliente").setFlexGrow(2);
        porAsignar.addColumn(PedidoResumenResponse::linea).setHeader("Línea").setAutoWidth(true).setFlexGrow(0);
        porAsignar.addColumn(PedidoResumenResponse::prendasAEntregar).setHeader("Prendas").setAutoWidth(true).setFlexGrow(0);
        porAsignar.addColumn(p -> Formatos.fecha(p.fechaEntregaEstimada())).setHeader("Entrega").setAutoWidth(true).setFlexGrow(0);
        porAsignar.addComponentColumn(p -> Ui.secundario("Asignar diseñador", VaadinIcon.USER_CHECK, e -> asignar(p.idPedido(), p.nroHoja(), null)))
                .setAutoWidth(true).setFlexGrow(0);
        Ui.lista(porAsignar).setSizeFull();
        Responsivo.tarjetas(porAsignar, p -> new Tarjeta(enlacePedido(p.idPedido(), p.nroHoja()))
                .subtitulo(p.nombreCliente())
                .dato("Línea", p.linea())
                .dato("Prendas", String.valueOf(p.prendasAEntregar()))
                .dato("Entrega", Formatos.fecha(p.fechaEntregaEstimada()))
                .botones(List.of(Accion.de(VaadinIcon.USER_CHECK, "Asignar diseñador", () -> asignar(p.idPedido(), p.nroHoja(), null)))));
        porAsignar.setEmptyStateText("No hay pedidos esperando diseñador.");

        pestanas.setSizeFull();
        pestanas.add(esDisenador() ? "Mi bandeja" : "Bandeja de diseños", bandeja);
        if (!esDisenador()) {           // asignar diseñador es de Ventas (Asesor) y del Administrador
            pestanas.add("Pedidos por asignar", porAsignar);
            pestanas.add("Control mensual", controlMensual());
        }

        add(Ui.encabezado("Diseño", Ui.secundario("Actualizar", VaadinIcon.REFRESH, e -> refrescar())),
                Ui.ayuda("Flujo: el asesor deja las pautas → el diseñador carga la muestra (imagen; cada carga es una versión nueva "
                        + "y el asesor recibe un aviso en la campana) → el cliente aprueba o pide cambios. Al aprobar, el pedido pasa a "
                        + "«Diseño Aprobado». La última observación del cliente se ve al pasar el mouse sobre la fila (en el celular, en la tarjeta)."),
                pestanas);
        refrescar();
    }

    // ------------------------------------------------------------------ control mensual (V21)

    private Component controlMensual() {
        int actual = LocalDate.now(clock).getYear();
        Select<Integer> anio = new Select<>();
        anio.setLabel("Año");
        anio.setItems(IntStream.rangeClosed(actual - 4, actual).boxed().sorted(Comparator.reverseOrder()).toList());
        anio.setValue(actual);
        anio.addClassName("campo-corto");

        Grid<Disenos.ResumenMensual> grid = new Grid<>();
        grid.addColumn(r -> nombreMes(r.mes())).setHeader("Mes").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(Disenos.ResumenMensual::disenador).setHeader("Diseñador").setFlexGrow(2);
        grid.addColumn(Disenos.ResumenMensual::asignados).setHeader("Asignados").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(Disenos.ResumenMensual::aprobados).setHeader("Aprobados").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(Disenos.ResumenMensual::revisiones).setHeader("Cambios pedidos").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(r -> horas(r.promedioHoras())).setHeader("Respuesta promedio").setAutoWidth(true).setFlexGrow(0);
        Ui.lista(grid).setSizeFull();
        Responsivo.tarjetas(grid, r -> new Tarjeta(nombreMes(r.mes()) + " · " + r.disenador())
                .dato("Asignados", String.valueOf(r.asignados()))
                .dato("Aprobados", String.valueOf(r.aprobados()))
                .dato("Cambios pedidos", String.valueOf(r.revisiones()))
                .dato("Respuesta promedio", horas(r.promedioHoras())));
        grid.setEmptyStateText("Sin diseños asignados en ese año.");

        Runnable cargar = () -> grid.setItems(disenos.resumenMensual(anio.getValue()));
        anio.addValueChangeListener(e -> cargar.run());
        cargar.run();

        VerticalLayout v = new VerticalLayout(Ui.filtros(anio),
                Ui.ayuda("Por mes de asignación: cuántos diseños recibió cada diseñador, cuántos aprobó el cliente, "
                        + "cuántas veces pidió cambios y el tiempo promedio desde la asignación hasta la aprobación."), grid);
        v.setPadding(false);
        v.setSizeFull();
        return v;
    }

    private static String nombreMes(int mes) {
        String m = Month.of(mes).getDisplayName(TextStyle.FULL, Formatos.LOCALE);
        return m.substring(0, 1).toUpperCase(Formatos.LOCALE) + m.substring(1);
    }

    private static String horas(java.math.BigDecimal h) {
        if (h == null) {
            return "—";
        }
        return h.compareTo(java.math.BigDecimal.valueOf(48)) >= 0
                ? h.divide(java.math.BigDecimal.valueOf(24), 1, java.math.RoundingMode.HALF_UP).toPlainString().replace('.', ',') + " días"
                : h.toPlainString().replace('.', ',') + " h";
    }

    // ------------------------------------------------------------------ pautas y muestras (V21)

    private Component indicadorPautas(DisenoResponse d) {
        boolean hay = (d.pautasTexto() != null && !d.pautasTexto().isBlank()) || d.imagenesPauta() > 0;
        String texto = !hay ? "Sin pautas"
                : d.imagenesPauta() > 0 ? "Ver (" + d.imagenesPauta() + " img.)" : "Ver";
        Button b = new Button(texto, VaadinIcon.CLIPBOARD_TEXT.create(), e -> abrirPautas(d));
        b.addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE);
        if (!hay) {
            b.addClassName("texto-ayuda");
        }
        return b;
    }

    private void abrirPautas(DisenoResponse d) {
        DisenoDialogos.pautas(disenos, d, DisenoDialogos.pautasEditables(d, !esDisenador()), usuarioActual.idUsuario(), this::refrescar);
    }

    private boolean esDisenador() {
        return usuarioActual.tieneRol(Roles.DISENADOR);
    }

    private void refrescar() {
        bandeja.setItems(esDisenador() ? disenos.bandejaDelDisenador(usuarioActual.idEmpleado()) : disenos.listarPendientes());
        porAsignar.setItems(pedidos.buscar(EstadoPedido.REGISTRADO, null, false, PageRequest.of(0, 200)).getContent());
        if (!esDisenador()) {
            pestanas.getTabAt(1).setLabel("Pedidos por asignar (" + porAsignar.getListDataView().getItemCount() + ")");
        }
    }

    private Component enlacePedido(Integer idPedido, String nroHoja) {
        Button b = new Button(nroHoja, e -> getUI().ifPresent(ui -> ui.navigate(PedidoDetalleView.class,
                new RouteParameters("id", String.valueOf(idPedido)))));
        b.addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE);
        return b;
    }

    private List<Accion> acciones(DisenoResponse d) {
        List<Accion> botones = new ArrayList<>();
        EstadoDiseno e = d.estadoDiseno();
        // Iniciar y cargar la muestra: el Diseñador (y el Administrador). Aprobar o pedir cambios lo
        // decide el cliente y lo registra Ventas (Asesor) o el Administrador.
        boolean disena = esDisenador() || usuarioActual.esAdministrador();
        boolean registraCliente = !esDisenador();
        if (disena && (e == EstadoDiseno.PENDIENTE || e == EstadoDiseno.RECHAZADO)) {
            botones.add(Accion.de(VaadinIcon.PLAY, e == EstadoDiseno.PENDIENTE ? "Iniciar trabajo" : "Retomar con los cambios", () -> {
                disenos.iniciarTrabajo(d.idDiseno());
                Ui.exito("Diseño " + d.nroDiseno() + " en proceso");
                refrescar();
            }));
        }
        if (disena && e != EstadoDiseno.APROBADO) {
            botones.add(Accion.de(VaadinIcon.UPLOAD, d.versionMuestra() == 0 ? "Cargar muestra" : "Cargar nueva versión",
                    () -> DisenoDialogos.cargarMuestra(disenos, d, usuarioActual.idUsuario(), this::refrescar)));
        }
        // Pautas: Ventas las escribe; el diseñador las lee (el texto dice si hay algo que ver)
        boolean hayPautas = (d.pautasTexto() != null && !d.pautasTexto().isBlank()) || d.imagenesPauta() > 0;
        String imgs = d.imagenesPauta() > 0 ? " (" + d.imagenesPauta() + " img.)" : "";
        if (registraCliente && e != EstadoDiseno.APROBADO) {
            botones.add(Accion.de(VaadinIcon.CLIPBOARD_TEXT, (hayPautas ? "Editar pautas" : "Escribir pautas") + imgs, () -> abrirPautas(d)));
        } else {
            botones.add(Accion.de(VaadinIcon.CLIPBOARD_TEXT, hayPautas ? "Ver pautas del asesor" + imgs : "Sin pautas del asesor",
                    () -> abrirPautas(d)).habilitada(hayPautas));
        }
        if (registraCliente && e == EstadoDiseno.EN_PROCESO) {
            botones.add(Accion.de(VaadinIcon.CHECK_CIRCLE, !d.tieneMuestra()
                    ? "Aprobar (primero carga la muestra)" : "El cliente aprobó el diseño", () -> Ui.confirmar(
                    "Aprobar diseño " + d.nroDiseno(),
                    "Un diseño aprobado ya no cambia y el pedido " + d.nroHoja() + " pasa a «Diseño Aprobado».",
                    "Aprobar", () -> {
                        disenos.aprobar(d.idDiseno());
                        Ui.exito("Diseño aprobado");
                        refrescar();
                    })).exito().habilitada(d.tieneMuestra()));
            botones.add(Accion.de(VaadinIcon.COMMENT_ELLIPSIS, "El cliente pidió cambios", () -> rechazar(d)).peligro());
        }
        if (e != EstadoDiseno.APROBADO && !esDisenador()) {
            botones.add(Accion.de(VaadinIcon.USER_CHECK, "Reasignar diseñador", () -> asignar(d.idPedido(), d.nroHoja(), d.idDisenador())));
        }
        return botones;
    }

    private void asignar(Integer idPedido, String nroHoja, Integer actual) {
        ComboBox<EmpleadoResponse> disenador = Selectores.empleado(empleados, Selectores.DISENO, "Diseñador");
        disenador.setRequiredIndicatorVisible(true);
        disenador.setWidthFull();
        List<EmpleadoResponse> deDiseno = empleados.listarPorArea(Selectores.DISENO);
        deDiseno.stream().filter(x -> !x.idEmpleado().equals(actual)).findFirst().ifPresent(disenador::setValue);
        Ui.dialogo((actual == null ? "Asignar diseñador · " : "Reasignar diseñador · ") + nroHoja, disenador, "Asignar", () -> {
            if (disenador.getValue() == null) {
                disenador.setInvalid(true);
                throw Ui.incompleto();
            }
            DisenoResponse r = disenos.asignar(new AsignarDisenoRequest(idPedido, disenador.getValue().idEmpleado()));
            Ui.exito("Diseño " + r.nroDiseno() + " asignado a " + r.nombreDisenador());
            refrescar();
        });
    }

    private void rechazar(DisenoResponse d) {
        TextArea obs = new TextArea("¿Qué cambios pidió el cliente?");
        obs.setWidthFull();
        obs.setRequiredIndicatorVisible(true);
        obs.addClassName("area-media");
        Ui.dialogo("Cambios pedidos · " + d.nroDiseno(), obs, "Registrar cambios", () -> {
            if (obs.getValue().isBlank()) {
                obs.setInvalid(true);
                throw Ui.incompleto();
            }
            disenos.rechazar(d.idDiseno(), obs.getValue().trim());
            Ui.exito("Registrado: el diseño vuelve a trabajarse (+1 revisión)");
            refrescar();
        });
    }
}
