package com.creconf.frontend.views.ventas;

import com.creconf.backend.dto.PedidoResumenResponse;
import com.creconf.backend.entity.EstadoPedido;
import com.creconf.backend.seguridad.Roles;
import com.creconf.backend.service.ClienteService;
import com.creconf.backend.service.EmpleadoService;
import com.creconf.backend.service.PedidoService;
import com.creconf.backend.service.ProductoService;
import com.creconf.backend.service.ProspectoService;
import com.creconf.backend.service.VarianteProductoService;
import com.creconf.frontend.seguridad.UsuarioActual;
import com.creconf.frontend.views.MainLayout;
import com.creconf.frontend.views.comunes.Accion;
import com.creconf.frontend.views.comunes.Estados;
import com.creconf.frontend.views.Formatos;
import com.creconf.frontend.views.comunes.Responsivo;
import com.creconf.frontend.views.comunes.Tarjeta;
import com.creconf.frontend.views.comunes.Ui;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouteParameters;
import jakarta.annotation.security.RolesAllowed;
import org.springframework.data.domain.PageRequest;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;

/**
 * V28 — Prospectos: clientes que dejaron su primer deposito (anticipo de diseño) y estan coordinando el
 * diseño. Aun no son pedidos: no cuentan en ventas ni en atrasos. Cuando el cliente aprueba el diseño se
 * confirman como pedido (numero PED-…); si no sigue, se descartan.
 */
@Route(value = "prospectos", layout = MainLayout.class)
@PageTitle("Prospectos | CRECONF")
@RolesAllowed({Roles.ADMINISTRADOR, Roles.ASESOR})
public class ProspectosView extends VerticalLayout {

    private final PedidoService pedidos;
    private final ProductoService productos;
    private final VarianteProductoService variantes;
    private final UsuarioActual usuario;
    private final Clock reloj;
    private final Grid<PedidoResumenResponse> grid = new Grid<>();
    private final Checkbox descartados = new Checkbox("Ver también los descartados");

    public ProspectosView(PedidoService pedidos, ProspectoService prospectos, ClienteService clientes,
                          EmpleadoService empleados, ProductoService productos, VarianteProductoService variantes,
                          UsuarioActual usuario, Clock reloj) {
        this.pedidos = pedidos;
        this.productos = productos;
        this.variantes = variantes;
        this.usuario = usuario;
        this.reloj = reloj;
        setSizeFull();

        grid.addColumn(PedidoResumenResponse::nroHoja).setHeader("Prospecto").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(PedidoResumenResponse::nombreCliente).setHeader("Cliente").setFlexGrow(3).setWidth("140px");
        var asesor = grid.addColumn(PedidoResumenResponse::nombreAsesor).setHeader("Asesor").setFlexGrow(1).setWidth("80px");
        grid.addComponentColumn(p -> Estados.pedido(p.estadoPedido())).setHeader("Estado").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(p -> Formatos.bs(p.montoAnticipo())).setHeader("Anticipo de diseño").setAutoWidth(true).setFlexGrow(0);
        var contacto = grid.addColumn(p -> Formatos.fecha(p.fechaIngreso().toLocalDate()))
                .setHeader("Primer contacto").setAutoWidth(true).setFlexGrow(0);
        Ui.anchoAcciones(grid.addComponentColumn(p -> Ui.acciones(acciones(p))).setHeader("Acciones"), 3);
        Ui.lista(grid).setSizeFull();
        Responsivo.soloPc(asesor, contacto);
        Responsivo.tarjetas(grid, p -> new Tarjeta(p.nroHoja())
                .subtitulo(p.nombreCliente())
                .etiquetas(Estados.pedido(p.estadoPedido()))
                .dato("Anticipo de diseño", Formatos.bs(p.montoAnticipo()))
                .dato("Primer contacto", Formatos.fecha(p.fechaIngreso().toLocalDate()))
                .dato("Asesor", p.nombreAsesor())
                .botones(acciones(p)));
        grid.addItemClickListener(e -> abrir(e.getItem().idPedido()));
        grid.setEmptyStateText("No hay prospectos. Se crean al registrar un cliente nuevo con su primer depósito.");
        descartados.addValueChangeListener(e -> refrescar());

        add(Ui.encabezado("Prospectos",
                        Ui.secundario("Prospecto de un cliente", VaadinIcon.PLUS, e -> ProspectoDialogos.nuevo(clientes,
                                prospectos, empleados, usuario, reloj, p -> abrir(p.idPedido()))),
                        Ui.primario("Nuevo cliente con depósito", VaadinIcon.USER_CHECK, e -> ProspectoDialogos.nuevoCliente(
                                clientes, prospectos, empleados, usuario, reloj, c -> refrescar(), p -> abrir(p.idPedido())))),
                Ui.ayuda("Un prospecto es un cliente que dejó su primer depósito para empezar el diseño: todavía no es un "
                        + "pedido. Asigna el diseñador desde su detalle; cuando el cliente apruebe el diseño, confírmalo "
                        + "como pedido con sus prendas y precios. El anticipo de diseño cuenta para el 50%."),
                Ui.filtros(descartados),
                grid);
        refrescar();
    }

    private List<Accion> acciones(PedidoResumenResponse p) {
        List<Accion> botones = new ArrayList<>();
        if (p.estadoPedido() == EstadoPedido.DISENO_APROBADO) {
            botones.add(Accion.de(VaadinIcon.CHECK_CIRCLE, "Confirmar pedido", () -> ProspectoDialogos.confirmar(pedidos,
                    productos, variantes, usuario, reloj, pedidos.buscarPorId(p.idPedido()), c -> abrir(c.idPedido()))).exito());
        }
        if (p.estadoPedido() != EstadoPedido.CANCELADO) {
            botones.add(Accion.de(VaadinIcon.CLOSE_CIRCLE, "Descartar", () -> ProspectoDialogos.descartar(pedidos, usuario,
                    pedidos.buscarPorId(p.idPedido()), this::refrescar)).peligro());
        }
        botones.add(Accion.de(VaadinIcon.EYE, "Ver detalle", () -> abrir(p.idPedido())));
        return botones;
    }

    private void abrir(Integer idPedido) {
        getUI().ifPresent(ui -> ui.navigate(PedidoDetalleView.class, new RouteParameters("id", String.valueOf(idPedido))));
    }

    private void refrescar() {
        grid.setItems(q -> pedidos.prospectos(descartados.getValue(), PageRequest.of(q.getPage(), q.getPageSize())).stream());
    }
}
