package com.creconf.frontend.views.ventas;

import com.creconf.backend.dto.ClienteResponse;
import com.creconf.backend.dto.PedidoResumenResponse;
import com.creconf.backend.entity.EstadoPedido;
import com.creconf.backend.seguridad.Roles;
import com.creconf.backend.service.ClienteService;
import com.creconf.backend.service.PedidoService;
import com.creconf.frontend.views.Formatos;
import com.creconf.frontend.views.MainLayout;
import com.creconf.frontend.views.comunes.Estados;
import com.creconf.frontend.views.comunes.Responsivo;
import com.creconf.frontend.views.comunes.Selectores;
import com.creconf.frontend.views.comunes.Tarjeta;
import com.creconf.frontend.views.comunes.Ui;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouteParameters;
import jakarta.annotation.security.RolesAllowed;
import org.springframework.data.domain.PageRequest;

/** CU15 Gestionar pedidos: lista con filtros; clic en un pedido abre su detalle. */
@Route(value = "pedidos", layout = MainLayout.class)
@PageTitle("Pedidos | CRECONF")
@RolesAllowed({Roles.ADMINISTRADOR, Roles.ASESOR})
public class PedidosView extends VerticalLayout implements BeforeEnterObserver {

    private final PedidoService pedidos;
    private final ClienteService clientes;
    private final Grid<PedidoResumenResponse> grid = new Grid<>();
    private final Select<EstadoPedido> estado = new Select<>();
    private final ComboBox<ClienteResponse> cliente;
    private final Checkbox atrasados = new Checkbox("Solo atrasados");

    public PedidosView(PedidoService pedidos, ClienteService clientes) {
        this.pedidos = pedidos;
        this.clientes = clientes;
        setSizeFull();

        estado.setLabel("Estado");
        estado.setItems(EstadoPedido.values());
        estado.setEmptySelectionAllowed(true);
        estado.setEmptySelectionCaption("Todos");
        estado.setItemLabelGenerator(e -> e == null ? "Todos" : e.getValorBd());
        estado.addValueChangeListener(e -> refrescar());
        cliente = Selectores.cliente(clientes, "Cliente");
        cliente.addClassName("filtro-ancho");
        cliente.addValueChangeListener(e -> refrescar());
        atrasados.addValueChangeListener(e -> refrescar());

        grid.addColumn(PedidoResumenResponse::nroHoja).setHeader("Hoja").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(PedidoResumenResponse::nombreCliente).setHeader("Cliente").setFlexGrow(3).setWidth("140px");
        var asesor = grid.addColumn(PedidoResumenResponse::nombreAsesor).setHeader("Asesor").setFlexGrow(1).setWidth("80px");
        grid.addComponentColumn(p -> Estados.pedido(p.estadoPedido())).setHeader("Estado").setAutoWidth(true).setFlexGrow(0);
        grid.addComponentColumn(p -> Estados.pago(p.estadoPago())).setHeader("Pago").setAutoWidth(true).setFlexGrow(0);
        var total = grid.addColumn(p -> Formatos.bs(p.totalPedido())).setHeader("Total").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(p -> Formatos.bs(p.saldoPendiente())).setHeader("Saldo").setAutoWidth(true).setFlexGrow(0);
        grid.addComponentColumn(p -> {
            Span fecha = new Span(Formatos.fecha(p.fechaEntregaEstimada()));
            Span celda = new Span(fecha);
            celda.addClassName("fecha-con-aviso");
            if (p.atrasado()) {
                celda.add(Estados.plazo(true));
            }
            return celda;
        }).setHeader("Entrega").setAutoWidth(true).setFlexGrow(0);
        Ui.lista(grid).setSizeFull();
        Responsivo.soloPc(asesor, total);
        Responsivo.tarjetas(grid, p -> new Tarjeta(p.nroHoja())
                .subtitulo(p.nombreCliente())
                .etiquetas(Estados.pedido(p.estadoPedido()), Estados.pago(p.estadoPago()))
                .etiquetas(p.atrasado() ? Estados.plazo(true) : null)
                .dato("Total", Formatos.bs(p.totalPedido()))
                .dato("Saldo", Formatos.bs(p.saldoPendiente()))
                .dato("Entrega", Formatos.fecha(p.fechaEntregaEstimada()))
                .dato("Asesor", p.nombreAsesor()));
        grid.addItemClickListener(e -> abrir(e.getItem()));
        grid.setEmptyStateText("No hay pedidos con estos filtros.");

        add(Ui.encabezado("Pedidos",
                        Ui.primario("Nuevo pedido", VaadinIcon.PLUS, e -> getUI().ifPresent(ui -> ui.navigate(NuevoPedidoView.class)))),
                Ui.filtros(estado, cliente, atrasados, Ui.ayuda("Elige un pedido para ver su detalle.")),
                grid);
        refrescar();
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        var parametros = event.getLocation().getQueryParameters();
        parametros.getSingleParameter("cliente").map(Integer::valueOf).map(clientes::buscarPorId).ifPresent(cliente::setValue);
        parametros.getSingleParameter("atrasados").ifPresent(x -> atrasados.setValue(true));
    }

    private void abrir(PedidoResumenResponse p) {
        getUI().ifPresent(ui -> ui.navigate(PedidoDetalleView.class,
                new RouteParameters("id", String.valueOf(p.idPedido()))));
    }

    private void refrescar() {
        Integer idCliente = cliente.getValue() == null ? null : cliente.getValue().idCliente();
        grid.setItems(q -> pedidos.buscar(estado.getValue(), idCliente, atrasados.getValue(),
                PageRequest.of(q.getPage(), q.getPageSize())).stream());
    }
}
