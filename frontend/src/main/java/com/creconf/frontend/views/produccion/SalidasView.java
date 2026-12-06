package com.creconf.frontend.views.produccion;

import com.creconf.backend.dto.ClienteResponse;
import com.creconf.backend.dto.EmpleadoResponse;
import com.creconf.backend.dto.Listas;
import com.creconf.backend.dto.Salidas;
import com.creconf.backend.entity.EstadoSalida;
import com.creconf.backend.entity.MoldeLista;
import com.creconf.backend.seguridad.Roles;
import com.creconf.backend.service.ClienteService;
import com.creconf.backend.service.EmpleadoService;
import com.creconf.backend.service.ListaConfirmadaService;
import com.creconf.backend.service.SalidaTallerService;
import com.creconf.frontend.seguridad.UsuarioActual;
import com.creconf.frontend.views.Formatos;
import com.creconf.frontend.views.MainLayout;
import com.creconf.frontend.views.comunes.*;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H4;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import jakarta.annotation.security.RolesAllowed;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Fase 3.7 · Salidas del taller (reemplaza la planilla «Respaldo tallajes – muestras prestadas», COD. 140503):
 * muestras, tallajes prestados a clientes y otros que salen del taller y deben volver, con su fecha
 * comprometida de devolucion. Estados: Fuera, Vence hoy, Vencido, Devuelto.
 */
@Route(value = "salidas", layout = MainLayout.class)
@PageTitle("Salidas del taller | CRECONF")
@RolesAllowed({Roles.ADMINISTRADOR, Roles.PRODUCCION, Roles.ALMACEN, Roles.ASESOR})
public class SalidasView extends VerticalLayout {

    /** Filtro de la lista: null = todas las que siguen fuera. */
    private enum Filtro {
        PENDIENTES("Pendientes de volver", null), VENCE_HOY("Vencen hoy", EstadoSalida.VENCE_HOY),
        VENCIDAS("Vencidas", EstadoSalida.VENCIDO), FUERA("Fuera (a tiempo)", EstadoSalida.FUERA),
        DEVUELTAS("Devueltas", EstadoSalida.DEVUELTO);

        final String texto;
        final EstadoSalida estado;

        Filtro(String texto, EstadoSalida estado) {
            this.texto = texto;
            this.estado = estado;
        }
    }

    private final SalidaTallerService salidas;
    private final ClienteService clientes;
    private final EmpleadoService empleados;
    private final ListaConfirmadaService listas;
    private final UsuarioActual usuarioActual;
    private final Clock clock;
    private final Grid<Salidas.Salida> grid = new Grid<>();
    private final Select<Filtro> filtro = new Select<>();
    private final TextField busqueda;
    private final Div resumen = new Div();

    public SalidasView(SalidaTallerService salidas, ClienteService clientes, EmpleadoService empleados,
                       ListaConfirmadaService listas, UsuarioActual usuarioActual, Clock clock) {
        this.salidas = salidas;
        this.clientes = clientes;
        this.empleados = empleados;
        this.listas = listas;
        this.usuarioActual = usuarioActual;
        this.clock = clock;
        setSizeFull();

        filtro.setLabel("Ver");
        filtro.setItems(Filtro.values());
        filtro.setItemLabelGenerator(f -> f.texto);
        filtro.setValue(Filtro.PENDIENTES);
        filtro.addClassName("filtro-ancho");
        filtro.addValueChangeListener(e -> refrescar());
        busqueda = Ui.busqueda("Buscar por Nº, cliente o prenda", this::refrescar);

        grid.addColumn(Salidas.Salida::nroSalida).setHeader("Nº").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(Salidas.Salida::tipo).setHeader("Tipo").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(s -> s.cliente() == null ? "—" : s.cliente()).setHeader("Cliente").setFlexGrow(2);
        var prendas = grid.addColumn(s -> s.prendas().isEmpty() ? s.descripcion() : s.totalPrendas() + " prendas")
                .setHeader("Qué salió").setFlexGrow(1).setWidth("110px");
        var salio = grid.addColumn(s -> Formatos.fechaHora(s.fechaSalida())).setHeader("Salió").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(s -> Formatos.fecha(s.fechaCompromiso())).setHeader("Devolver hasta").setAutoWidth(true).setFlexGrow(0);
        grid.addComponentColumn(this::estado).setHeader("Estado").setAutoWidth(true).setFlexGrow(0);
        var encargado = grid.addColumn(Salidas.Salida::encargado).setHeader("Encargado").setFlexGrow(1).setWidth("130px");
        Ui.anchoAcciones(grid.addComponentColumn(s -> Ui.acciones(acciones(s))).setHeader("Acciones"), 2);
        Ui.lista(grid).setSizeFull();
        grid.setTooltipGenerator(s -> s.prendas().isEmpty() ? s.descripcion() : s.resumen());
        Responsivo.soloPc(prendas, salio, encargado);
        Responsivo.tarjetas(grid, s -> new Tarjeta(s.nroSalida() + " · " + s.tipo())
                .subtitulo(s.cliente())
                .etiquetas(estado(s))
                .dato("Qué salió", s.prendas().isEmpty() ? s.descripcion() : s.resumen())
                .dato("Salió", Formatos.fechaHora(s.fechaSalida()))
                .dato("Devolver hasta", Formatos.fecha(s.fechaCompromiso()))
                .dato("Encargado", s.encargado())
                .dato("Devuelto", s.fechaDevolucion() == null ? null : Formatos.fechaHora(s.fechaDevolucion()) + " · recibió " + s.recibe())
                .botones(acciones(s)));
        grid.setEmptyStateText("No hay salidas con este filtro.");
        resumen.addClassName("lista-resumen");

        add(Ui.encabezado("Salidas del taller",
                        Ui.primario("Registrar salida", VaadinIcon.SIGN_OUT, e -> registrar()),
                        Ui.secundario("Actualizar", VaadinIcon.REFRESH, e -> refrescar())),
                Ui.ayuda("Muestras, tallajes prestados a clientes y todo lo que sale del taller y debe volver "
                        + "(reemplaza la planilla «Respaldo tallajes – muestras prestadas», COD. 140503). "
                        + "La hora de salida y de devolución la pone el sistema."),
                resumen, Ui.filtros(filtro, busqueda), grid);
        refrescar();
    }

    private void refrescar() {
        grid.setItems(salidas.listar(filtro.getValue().estado, busqueda.getValue()));
        Salidas.Conteo c = salidas.conteo();
        resumen.removeAll();
        resumen.add(Ui.etiqueta(c.fuera() + " fuera", Ui.Tono.INFO),
                Ui.etiqueta(c.venceHoy() + " vencen hoy", c.venceHoy() > 0 ? Ui.Tono.ALERTA : Ui.Tono.NEUTRO),
                Ui.etiqueta(c.vencidas() + " vencidas", c.vencidas() > 0 ? Ui.Tono.ERROR : Ui.Tono.NEUTRO));
    }

    private Span estado(Salidas.Salida s) {
        return switch (s.estado()) {
            case FUERA -> Ui.etiqueta("Fuera", Ui.Tono.INFO);
            case VENCE_HOY -> Ui.etiqueta("Vence hoy", Ui.Tono.ALERTA);
            case VENCIDO -> Ui.etiqueta("Vencido · " + s.diasDeAtraso() + (s.diasDeAtraso() == 1 ? " día" : " días"), Ui.Tono.ERROR);
            case DEVUELTO -> Ui.etiqueta("Devuelto", Ui.Tono.EXITO);
        };
    }

    private List<Accion> acciones(Salidas.Salida s) {
        List<Accion> a = new ArrayList<>();
        a.add(Accion.de(VaadinIcon.EYE, "Ver detalle", () -> ver(s)));
        if (s.fechaDevolucion() == null) {
            a.add(Accion.de(VaadinIcon.SIGN_IN, "Registrar devolución", () -> devolver(s)).exito());
        }
        return a;
    }

    // ------------------------------------------------------------------ registrar

    private void registrar() {
        Select<String> tipo = new Select<>();
        tipo.setLabel("Qué sale");
        tipo.setItems(salidas.tipos());
        tipo.setValue("Tallaje");
        ComboBox<ClienteResponse> cliente = Selectores.cliente(clientes, "Cliente");
        cliente.setRequiredIndicatorVisible(true);
        ComboBox<EmpleadoResponse> asesor = Selectores.empleado(empleados, Selectores.VENTAS, "Asesor");
        asesor.setClearButtonVisible(true);
        ComboBox<EmpleadoResponse> encargado = personal("Encargado");
        DatePicker compromiso = Ui.fecha("Devolver hasta");
        compromiso.setMin(LocalDate.now(clock));
        compromiso.setRequiredIndicatorVisible(true);
        TextField descripcion = new TextField("Descripción");
        descripcion.setPlaceholder("Ej.: muestra de tela, polera de exhibición");
        TextArea observacion = new TextArea("Observación");
        if (usuarioActual.tieneRol(Roles.ASESOR)) {
            empleados.listarPorArea(Selectores.VENTAS).stream().filter(e -> e.idUsuario().equals(usuarioActual.idUsuario()))
                    .findFirst().ifPresent(asesor::setValue);
        }
        tipo.addValueChangeListener(e -> cliente.setRequiredIndicatorVisible(!"Otro".equals(e.getValue())));

        FormLayout form = Ui.columnas(new FormLayout(tipo, cliente, asesor, encargado, compromiso, descripcion, observacion), 2);
        form.setColspan(observacion, 2);

        // prendas por molde y talla
        List<Salidas.Prenda> prendas = new ArrayList<>();
        Grid<Salidas.Prenda> lista = new Grid<>();
        lista.addColumn(p -> p.molde().getValorBd()).setHeader("Molde").setAutoWidth(true).setFlexGrow(0);
        lista.addColumn(Salidas.Prenda::talla).setHeader("Talla").setAutoWidth(true).setFlexGrow(0);
        lista.addColumn(Salidas.Prenda::prenda).setHeader("Prenda").setFlexGrow(1);
        lista.addColumn(Salidas.Prenda::cantidad).setHeader("Cant.").setAutoWidth(true).setFlexGrow(0);
        lista.addComponentColumn(p -> Ui.icono(VaadinIcon.TRASH, "Quitar", e -> {
            prendas.remove(p);
            lista.setItems(prendas);
        })).setAutoWidth(true).setFlexGrow(0);
        lista.setAllRowsVisible(true);
        lista.setEmptyStateText("Agrega las prendas o tallas que salen.");
        Ui.lista(lista);

        List<Listas.Talla> tallas = listas.tallas(false);
        Select<MoldeLista> molde = new Select<>();
        molde.setLabel("Molde");
        molde.setItems(MoldeLista.values());
        molde.setItemLabelGenerator(MoldeLista::getValorBd);
        Select<String> talla = new Select<>();
        talla.setLabel("Talla");
        molde.addValueChangeListener(e -> {
            talla.setItems(tallas.stream().filter(t -> t.molde() == e.getValue()).map(Listas.Talla::nombre).toList());
            talla.setValue(null);
        });
        molde.setValue(MoldeLista.HOMBRE);
        ComboBox<String> prenda = new ComboBox<>("Prenda");
        prenda.setItems(listas.tiposDePrenda().stream().map(Listas.TipoPrenda::nombre).toList());
        prenda.setAllowCustomValue(true);
        prenda.addCustomValueSetListener(e -> prenda.setValue(e.getDetail()));
        prenda.setValue("Conjunto");
        IntegerField cantidad = new IntegerField("Cantidad");
        cantidad.setMin(1);
        cantidad.setValue(1);
        cantidad.addClassName("campo-corto");
        Button agregar = Ui.secundario("Agregar", VaadinIcon.PLUS, e -> {
            if (molde.getValue() == null || talla.getValue() == null || prenda.getValue() == null
                    || cantidad.getValue() == null || cantidad.getValue() < 1) {
                Ui.aviso("Elige molde, talla, prenda y una cantidad");
                return;
            }
            prendas.add(new Salidas.Prenda(molde.getValue(), talla.getValue(), prenda.getValue(), cantidad.getValue()));
            lista.setItems(prendas);
            cantidad.setValue(1);
        });

        VerticalLayout contenido = new VerticalLayout(form, new H4("Prendas o tallas que salen"),
                Ui.filaCampos(molde, talla, prenda, cantidad, agregar), lista);
        contenido.setPadding(false);
        Ui.dialogo("Registrar salida del taller", contenido, "Registrar salida", () -> {
            boolean faltan = compromiso.getValue() == null || encargado.getValue() == null
                    || (!"Otro".equals(tipo.getValue()) && cliente.getValue() == null);
            compromiso.setInvalid(compromiso.getValue() == null);
            encargado.setInvalid(encargado.getValue() == null);
            cliente.setInvalid(!"Otro".equals(tipo.getValue()) && cliente.getValue() == null);
            if (faltan) {
                throw Ui.incompleto();
            }
            Salidas.Salida s = salidas.registrar(new Salidas.Registrar(tipo.getValue(),
                    cliente.getValue() == null ? null : cliente.getValue().idCliente(),
                    asesor.getValue() == null ? null : asesor.getValue().idEmpleado(), encargado.getValue().idEmpleado(),
                    descripcion.getValue(), observacion.getValue(), compromiso.getValue(), prendas), usuarioActual.idUsuario());
            Ui.exito("Salida " + s.nroSalida() + " registrada · devolver hasta el " + Formatos.fecha(s.fechaCompromiso()));
            refrescar();
        }).addClassName("dialogo-ancho");
    }

    /** Personal habilitado de todas las areas; por defecto, quien esta usando el sistema. */
    private ComboBox<EmpleadoResponse> personal(String etiqueta) {
        ComboBox<EmpleadoResponse> c = new ComboBox<>(etiqueta);
        List<EmpleadoResponse> todos = empleados.listarTodos().stream().filter(EmpleadoResponse::habilitado).toList();
        c.setItems(todos);
        c.setItemLabelGenerator(e -> e.nombre() + " · " + e.areaResponsable());
        c.setRequiredIndicatorVisible(true);
        todos.stream().filter(e -> e.idUsuario().equals(usuarioActual.idUsuario())).findFirst().ifPresent(c::setValue);
        return c;
    }

    // ------------------------------------------------------------------ devolver y ver

    private void devolver(Salidas.Salida s) {
        ComboBox<EmpleadoResponse> recibe = personal("Recibe en el taller");
        recibe.setWidthFull();
        TextField devueltoPor = new TextField("Quién la trajo (opcional)");
        devueltoPor.setPlaceholder("Ej.: delegado del club, el asesor");
        devueltoPor.setMaxLength(150);
        devueltoPor.setWidthFull();
        TextArea obs = new TextArea("Observación (opcional)");
        obs.setPlaceholder("Ej.: volvió completo, una polera con mancha");
        obs.setWidthFull();
        VerticalLayout contenido = new VerticalLayout(
                Ui.ayuda((s.prendas().isEmpty() ? s.descripcion() : s.resumen()) + (s.cliente() == null ? "" : " · " + s.cliente())),
                recibe, devueltoPor, obs);
        contenido.setPadding(false);
        Ui.dialogo("Devolución · " + s.nroSalida(), contenido, "Registrar devolución", () -> {
            if (recibe.getValue() == null) {
                recibe.setInvalid(true);
                throw Ui.incompleto();
            }
            salidas.devolver(new Salidas.Devolver(s.idSalida(), recibe.getValue().idEmpleado(), devueltoPor.getValue(), obs.getValue()));
            Ui.exito("Devolución de " + s.nroSalida() + " registrada");
            refrescar();
        }).addClassName("dialogo-angosto");
    }

    private void ver(Salidas.Salida s) {
        List<Component> datos = new ArrayList<>(List.of(
                Ui.dato("Tipo", s.tipo()),
                Ui.dato("Estado", estado(s)),
                Ui.dato("Cliente", s.cliente()),
                Ui.dato("Asesor", s.asesor()),
                Ui.dato("Encargado", s.encargado()),
                Ui.dato("Salió", Formatos.fechaHora(s.fechaSalida()) + " · registró " + s.registro()),
                Ui.dato("Devolver hasta", Formatos.fecha(s.fechaCompromiso())),
                Ui.dato("Descripción", s.descripcion()),
                Ui.dato("Observación", s.observacion())));
        if (s.fechaDevolucion() != null) {
            datos.add(Ui.dato("Devuelto", Formatos.fechaHora(s.fechaDevolucion())));
            datos.add(Ui.dato("Recibió", s.recibe()));
            datos.add(Ui.dato("Lo trajo", s.devueltoPor()));
            datos.add(Ui.dato("Observación de la devolución", s.observacionDevolucion()));
        }
        VerticalLayout v = new VerticalLayout(Ui.ficha(datos.toArray(Component[]::new)));
        v.setPadding(false);
        if (!s.prendas().isEmpty()) {
            Grid<Salidas.Prenda> g = new Grid<>();
            g.addColumn(p -> p.molde().getValorBd()).setHeader("Molde").setAutoWidth(true).setFlexGrow(0);
            g.addColumn(Salidas.Prenda::talla).setHeader("Talla").setAutoWidth(true).setFlexGrow(0);
            g.addColumn(Salidas.Prenda::prenda).setHeader("Prenda").setFlexGrow(1);
            g.addColumn(Salidas.Prenda::cantidad).setHeader("Cantidad").setAutoWidth(true).setFlexGrow(0);
            g.setItems(s.prendas());
            g.setAllRowsVisible(true);
            Ui.lista(g);
            v.add(new H4("Prendas (" + s.totalPrendas() + ")"), g);
        }
        Ui.ver("Salida " + s.nroSalida(), v).addClassName("dialogo-ancho");
    }
}
