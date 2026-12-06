package com.creconf.frontend.views.ventas;

import com.creconf.backend.dto.ClienteResponse;
import com.creconf.backend.dto.PedidoResumenResponse;
import com.creconf.backend.seguridad.Roles;
import com.creconf.backend.service.ClienteService;
import com.creconf.backend.service.PedidoService;
import com.creconf.frontend.seguridad.UsuarioActual;
import com.creconf.frontend.views.Formatos;
import com.creconf.frontend.views.MainLayout;
import com.creconf.frontend.views.comunes.Accion;
import com.creconf.frontend.views.comunes.Descargas;
import com.creconf.frontend.views.comunes.Estados;
import com.creconf.frontend.views.comunes.Responsivo;
import com.creconf.frontend.views.comunes.Tarjeta;
import com.creconf.frontend.views.comunes.Ui;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.QueryParameters;
import com.vaadin.flow.router.Route;
import jakarta.annotation.security.RolesAllowed;
import org.springframework.data.domain.PageRequest;

import java.time.Clock;
import java.time.LocalDate;
import java.time.Month;
import java.time.format.TextStyle;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * CU07 Gestionar clientes: buscar, crear, editar, deshabilitar, ver su ficha (con "Cliente desde",
 * quien lo registro e historial de pedidos) y los cumpleaños del mes (Fase 3.1, V17).
 * Con ?cumple=hoy (recordatorio del Inicio) se abren los cumpleaños apenas se entra.
 */
@Route(value = "clientes", layout = MainLayout.class)
@PageTitle("Clientes | CRECONF")
@RolesAllowed({Roles.ADMINISTRADOR, Roles.ASESOR})
public class ClientesView extends VerticalLayout implements BeforeEnterObserver {

    private static final Locale ES = Locale.forLanguageTag("es-BO");

    private final ClienteService clientes;
    private final PedidoService pedidos;
    private final com.creconf.backend.service.ConveniosService convenios;
    private final UsuarioActual usuarioActual;
    private final Clock reloj;
    private final Grid<ClienteResponse> grid = new Grid<>();
    private final TextField buscar = Ui.busqueda("Buscar por nombre, documento o ciudad…", this::refrescar);
    private final Checkbox verDeshabilitados = new Checkbox("Mostrar deshabilitados");

    public ClientesView(ClienteService clientes, PedidoService pedidos, UsuarioActual usuarioActual, Clock reloj,
                        com.creconf.backend.service.ConveniosService convenios,
                        com.creconf.backend.service.ProspectoService prospectos,
                        com.creconf.backend.service.EmpleadoService empleados,
                        com.creconf.backend.service.ExportacionService exportacion) {
        this.clientes = clientes;
        this.convenios = convenios;
        this.pedidos = pedidos;
        this.usuarioActual = usuarioActual;
        this.reloj = reloj;
        setSizeFull();

        verDeshabilitados.addValueChangeListener(e -> refrescar());

        grid.addColumn(ClienteResponse::nombre).setHeader("Nombre").setFlexGrow(3);
        grid.addColumn(ClienteResponse::nroDocumento).setHeader("Nº documento").setAutoWidth(true).setFlexGrow(0);
        var telefono = grid.addColumn(ClienteResponse::telefono).setHeader("Teléfono").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(ClienteResponse::ciudad).setHeader("Ciudad").setFlexGrow(1);
        var desde = grid.addColumn(c -> c.fechaRegistro() == null ? "" : Formatos.fecha(c.fechaRegistro().toLocalDate()))
                .setHeader("Cliente desde").setAutoWidth(true).setFlexGrow(0);
        grid.addComponentColumn(c -> Estados.habilitado(c.habilitado())).setHeader("Estado").setAutoWidth(true).setFlexGrow(0);
        Ui.anchoAcciones(grid.addComponentColumn(c -> Ui.acciones(acciones(c))).setHeader("Acciones"), usuarioActual.esAdministrador() ? 6 : 5);
        Responsivo.soloPc(telefono, desde);
        Ui.lista(grid).setSizeFull();
        Responsivo.tarjetas(grid, c -> new Tarjeta(c.nombre())
                .subtitulo("CI/NIT " + c.nroDocumento())
                .etiquetas(Estados.habilitado(c.habilitado()))
                .dato("Teléfono", c.telefono())
                .dato("Ciudad", c.ciudad())
                .dato("Cliente desde", c.fechaRegistro() == null ? "" : Formatos.fecha(c.fechaRegistro().toLocalDate()))
                .acciones(acciones(c)));

        // La cartera de clientes es el dato mas sensible: solo el Administrador la descarga (y queda en la bitacora)
        com.vaadin.flow.component.Component descargas = usuarioActual.esAdministrador()
                ? Descargas.botones(exportacion, usuarioActual, this::tabla) : new com.vaadin.flow.component.html.Span();
        add(Ui.encabezado("Clientes", descargas,
                        Ui.secundario("Cumpleaños", VaadinIcon.GIFT, e -> cumpleanos()),
                        // V28: el cliente nuevo puede dejar su primer deposito (queda como prospecto)
                        Ui.primario("Nuevo cliente", VaadinIcon.PLUS,
                                e -> ProspectoDialogos.nuevoCliente(clientes, prospectos, empleados, usuarioActual, reloj,
                                        c -> refrescar(), p -> getUI().ifPresent(ui -> ui.navigate(PedidoDetalleView.class,
                                                new com.vaadin.flow.router.RouteParameters("id", String.valueOf(p.idPedido()))))))),
                Ui.filtros(buscar, verDeshabilitados),
                grid);
        refrescar();
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        if (event.getLocation().getQueryParameters().getParameters().containsKey("cumple")) {
            cumpleanos();
        }
    }

    private List<Accion> acciones(ClienteResponse c) {
        Accion estado = c.habilitado()
                ? Accion.de(VaadinIcon.BAN, "Deshabilitar", () -> {
                    clientes.deshabilitar(c.idCliente());
                    Ui.exito("Cliente deshabilitado");
                    refrescar();
                })
                : Accion.de(VaadinIcon.CHECK, "Habilitar", () -> {
                    clientes.habilitar(c.idCliente());
                    Ui.exito("Cliente habilitado");
                    refrescar();
                });
        List<Accion> lista = new java.util.ArrayList<>(List.of(
                Accion.de(VaadinIcon.USER_CARD, "Ver ficha", () -> ficha(c)),
                Accion.de(VaadinIcon.EDIT, "Editar",
                        () -> ClienteDialogo.abrir(clientes, usuarioActual.idUsuario(), c, x -> refrescar())),
                Accion.de(VaadinIcon.CLIPBOARD_TEXT, "Ver sus pedidos", () -> getUI().ifPresent(ui -> ui.navigate(
                        PedidosView.class, QueryParameters.simple(Map.of("cliente", String.valueOf(c.idCliente())))))),
                Accion.de(VaadinIcon.FILE_TEXT_O, "Ver sus cotizaciones", () -> getUI().ifPresent(ui -> ui.navigate(
                        CotizacionesView.class, QueryParameters.simple(Map.of("cliente", String.valueOf(c.idCliente())))))),
                estado));
        if (usuarioActual.esAdministrador()) {      // las alianzas las maneja el Administrador
            lista.add(4, Accion.de(VaadinIcon.HANDSHAKE, c.alianza() == null ? "Asignar alianza" : "Alianza: " + c.alianza(),
                    () -> alianza(c)));
        }
        return lista;
    }

    /** Asigna o quita el club aliado del cliente (V20). Queda quien y cuando lo hizo. */
    private void alianza(ClienteResponse c) {
        com.vaadin.flow.component.select.Select<com.creconf.backend.dto.Comerciales.Alianza> alianza =
                new com.vaadin.flow.component.select.Select<>();
        alianza.setLabel("Alianza");
        List<com.creconf.backend.dto.Comerciales.Alianza> habilitadas = convenios.alianzas().stream()
                .filter(com.creconf.backend.dto.Comerciales.Alianza::habilitada).toList();
        alianza.setItems(habilitadas);
        alianza.setItemLabelGenerator(a -> a == null ? "Sin alianza"
                : a.nombre() + " (" + Formatos.porcentaje(a.porcentaje()) + ")" + (a.vigente() ? "" : " · fuera de vigencia"));
        alianza.setEmptySelectionAllowed(true);
        alianza.setEmptySelectionCaption("Sin alianza");
        habilitadas.stream().filter(a -> a.idAlianza().equals(c.idAlianza())).findFirst().ifPresent(alianza::setValue);
        alianza.setHelperText(habilitadas.isEmpty() ? "No hay alianzas: créalas en Catálogo → Alianzas."
                : "Su descuento se aplica solo en las proformas del cliente.");
        Ui.dialogo("Alianza · " + c.nombre(), alianza, "Guardar", () -> {
            ClienteResponse r = convenios.asignarAlianza(c.idCliente(),
                    alianza.getValue() == null ? null : alianza.getValue().idAlianza(), usuarioActual.idUsuario());
            Ui.exito(r.alianza() == null ? "«" + c.nombre() + "» quedó sin alianza"
                    : "«" + c.nombre() + "» ahora es de la alianza " + r.alianza());
            refrescar();
        }).addClassName("dialogo-angosto");
    }

    /** Los clientes con la busqueda y el filtro de la pantalla. */
    private com.creconf.backend.dto.Exportacion.Tabla tabla() {
        if (!usuarioActual.esAdministrador()) {
            throw new com.creconf.backend.exception.ReglaDeNegocioException("Solo el Administrador descarga la lista de clientes");
        }
        List<ClienteResponse> lista = clientes.buscar(buscar.getValue(), verDeshabilitados.getValue(),
                PageRequest.of(0, com.creconf.backend.service.ExportacionService.MAX_FILAS_XLSX + 1)).getContent();
        String filtro = (buscar.getValue() == null || buscar.getValue().isBlank() ? "" : "Búsqueda: «" + buscar.getValue().trim() + "» · ")
                + (verDeshabilitados.getValue() ? "con deshabilitados" : "solo habilitados");
        return new com.creconf.backend.dto.Exportacion.Tabla("Clientes", filtro,
                List.of(com.creconf.backend.dto.Exportacion.Columna.texto("Nombre"),
                        com.creconf.backend.dto.Exportacion.Columna.texto("Nº documento"),
                        com.creconf.backend.dto.Exportacion.Columna.texto("Teléfono"),
                        com.creconf.backend.dto.Exportacion.Columna.texto("Ciudad"),
                        com.creconf.backend.dto.Exportacion.Columna.texto("Correo"),
                        com.creconf.backend.dto.Exportacion.Columna.fecha("Nacimiento"),
                        com.creconf.backend.dto.Exportacion.Columna.fecha("Cliente desde"),
                        com.creconf.backend.dto.Exportacion.Columna.texto("Alianza"),
                        com.creconf.backend.dto.Exportacion.Columna.texto("Estado")),
                lista.stream().map(c -> java.util.Arrays.<Object>asList(c.nombre(), c.nroDocumento(), c.telefono(),
                        c.ciudad(), c.email(), c.fechaNacimiento(),
                        c.fechaRegistro() == null ? null : c.fechaRegistro().toLocalDate(), c.alianza(),
                        c.habilitado() ? "Habilitado" : "Deshabilitado")).toList());
    }

    private void refrescar() {
        grid.setItems(q -> clientes.buscar(buscar.getValue(), verDeshabilitados.getValue(),
                PageRequest.of(q.getPage(), q.getPageSize())).stream());
    }

    // ------------------------------------------------------------------ ficha del cliente

    private void ficha(ClienteResponse resumen) {
        ClienteResponse c = clientes.buscarPorId(resumen.idCliente());
        Div datos = Ui.ficha(
                Ui.dato("Documento (CI/NIT)", c.nroDocumento()),
                Ui.dato("Teléfono", c.telefono() == null ? "—" : c.telefono()),
                Ui.dato("Ciudad", c.ciudad()),
                Ui.dato("Cumpleaños", c.fechaNacimiento() == null ? "Sin registrar" : cumpleanosTexto(c)),
                Ui.dato("Cliente desde", c.fechaRegistro() == null ? "—" : Formatos.fechaHora(c.fechaRegistro())),
                Ui.dato("Registrado por", c.registradoPor() == null ? "Sin dato (cliente anterior)" : c.registradoPor()),
                Ui.dato("Alianza", c.alianza() == null ? "Ninguna" : c.alianza() + " (" + Formatos.porcentaje(c.porcentajeAlianza()) + " de descuento)"),
                Ui.dato("Estado", Estados.habilitado(c.habilitado())));

        Grid<PedidoResumenResponse> historial = new Grid<>();
        historial.addColumn(PedidoResumenResponse::nroHoja).setHeader("Hoja").setAutoWidth(true).setFlexGrow(0);
        historial.addColumn(p -> Formatos.fecha(p.fechaIngreso().toLocalDate())).setHeader("Ingreso").setAutoWidth(true).setFlexGrow(0);
        historial.addColumn(PedidoResumenResponse::linea).setHeader("Línea").setAutoWidth(true).setFlexGrow(0);
        historial.addColumn(PedidoResumenResponse::prendasAEntregar).setHeader("Prendas").setAutoWidth(true).setFlexGrow(0);
        historial.addComponentColumn(p -> Estados.pedido(p.estadoPedido())).setHeader("Estado").setFlexGrow(1);
        historial.addColumn(p -> Formatos.bs(p.totalPedido())).setHeader("Total").setAutoWidth(true).setFlexGrow(0);
        List<PedidoResumenResponse> lista = pedidos.listarPorCliente(c.idCliente(), PageRequest.of(0, 50)).getContent();
        historial.setItems(lista);
        Ui.lista(historial).setAllRowsVisible(true);
        Responsivo.tarjetas(historial, p -> new Tarjeta(p.nroHoja())
                .subtitulo(Formatos.fecha(p.fechaIngreso().toLocalDate()) + " · " + p.linea())
                .etiquetas(Estados.pedido(p.estadoPedido()))
                .dato("Prendas", String.valueOf(p.prendasAEntregar()))
                .dato("Total", Formatos.bs(p.totalPedido())));

        VerticalLayout contenido = new VerticalLayout(datos, new H3("Historial de pedidos (" + lista.size() + ")"),
                lista.isEmpty() ? Ui.ayuda("Todavía no tiene pedidos.") : historial,
                Ui.ayuda("Las cantidades por talla y tipo de prenda se verán aquí cuando se cargue la lista confirmada de cada pedido."));
        contenido.setPadding(false);
        Ui.ver(c.nombre(), contenido).addClassName("dialogo-ancho");
    }

    private String cumpleanosTexto(ClienteResponse c) {
        LocalDate n = c.fechaNacimiento();
        return n.getDayOfMonth() + " de " + n.getMonth().getDisplayName(TextStyle.FULL, ES)
                + " de " + n.getYear() + " (" + edad(n, LocalDate.now(reloj)) + " años)";
    }

    private static int edad(LocalDate nacimiento, LocalDate hoy) {
        return java.time.Period.between(nacimiento, hoy).getYears();
    }

    // ------------------------------------------------------------------ cumpleaños

    private void cumpleanos() {
        LocalDate hoy = LocalDate.now(reloj);
        Select<Month> mes = new Select<>();
        mes.setLabel("Mes");
        mes.setItems(Month.values());
        mes.setItemLabelGenerator(m -> {
            String n = m.getDisplayName(TextStyle.FULL, ES);
            return Character.toUpperCase(n.charAt(0)) + n.substring(1);
        });
        mes.setValue(hoy.getMonth());

        List<ClienteResponse> deHoy = clientes.cumpleanosDeHoy();
        Component hoyCaja = deHoy.isEmpty()
                ? Ui.ayuda("Hoy no cumple años ningún cliente.")
                : Ui.caja("Hoy cumple" + (deHoy.size() == 1 ? " " : "n ") + String.join(", ",
                        deHoy.stream().map(ClienteResponse::nombre).toList()) + ". ¡Buen momento para saludar!", Ui.Tono.INFO);

        Grid<ClienteResponse> lista = new Grid<>();
        lista.addColumn(c -> c.fechaNacimiento().getDayOfMonth()).setHeader("Día").setAutoWidth(true).setFlexGrow(0);
        lista.addColumn(ClienteResponse::nombre).setHeader("Cliente").setFlexGrow(2);
        lista.addColumn(c -> c.telefono() == null ? "" : c.telefono()).setHeader("Teléfono").setAutoWidth(true).setFlexGrow(0);
        lista.addColumn(c -> "Cumple " + edad(c.fechaNacimiento(), c.fechaNacimiento().withYear(hoy.getYear())) + " años")
                .setHeader("Edad").setAutoWidth(true).setFlexGrow(0);
        lista.addComponentColumn(c -> esHoy(c, hoy) ? Ui.etiqueta("Hoy", Ui.Tono.EXITO) : new Div())
                .setHeader("").setAutoWidth(true).setFlexGrow(0);
        Ui.lista(lista).setAllRowsVisible(true);
        Responsivo.tarjetas(lista, c -> new Tarjeta(c.nombre())
                .subtitulo(c.fechaNacimiento().getDayOfMonth() + " de " + c.fechaNacimiento().getMonth().getDisplayName(TextStyle.FULL, ES))
                .etiquetas(esHoy(c, hoy) ? Ui.etiqueta("Hoy", Ui.Tono.EXITO) : new Div())
                .dato("Teléfono", c.telefono())
                .dato("Edad", "Cumple " + edad(c.fechaNacimiento(), c.fechaNacimiento().withYear(hoy.getYear())) + " años"));
        Div vacio = new Div(Ui.ayuda("Nadie cumple años en este mes (o no tienen el cumpleaños registrado)."));

        Runnable cargar = () -> {
            List<ClienteResponse> delMes = clientes.cumpleanosDelMes(mes.getValue().getValue());
            lista.setItems(delMes);
            lista.setVisible(!delMes.isEmpty());
            vacio.setVisible(delMes.isEmpty());
        };
        mes.addValueChangeListener(e -> cargar.run());
        cargar.run();

        VerticalLayout contenido = new VerticalLayout(hoyCaja, mes, lista, vacio);
        contenido.setPadding(false);
        Ui.ver("Cumpleaños de clientes", contenido);
    }

    private static boolean esHoy(ClienteResponse c, LocalDate hoy) {
        LocalDate n = c.fechaNacimiento();
        boolean veintinueve = n.getMonth() == Month.FEBRUARY && n.getDayOfMonth() == 29
                && hoy.getMonth() == Month.FEBRUARY && hoy.getDayOfMonth() == 28 && !hoy.isLeapYear();
        return veintinueve || (n.getMonth() == hoy.getMonth() && n.getDayOfMonth() == hoy.getDayOfMonth());
    }
}
