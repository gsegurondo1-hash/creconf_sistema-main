package com.creconf.frontend.views.ventas;

import com.creconf.backend.dto.Exportacion;
import com.creconf.backend.dto.FacturaResponse;
import com.creconf.backend.service.ExportacionService;
import com.creconf.frontend.seguridad.UsuarioActual;
import com.creconf.backend.dto.PedidoResumenResponse;
import com.creconf.backend.entity.EstadoFactura;
import com.creconf.backend.entity.EstadoPago;
import com.creconf.backend.entity.EstadoPedido;
import com.creconf.backend.seguridad.Roles;
import com.creconf.backend.service.FacturaService;
import com.creconf.backend.service.PedidoService;
import com.creconf.frontend.views.Formatos;
import com.creconf.frontend.views.MainLayout;
import com.creconf.frontend.views.comunes.*;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouteParameters;
import jakarta.annotation.security.RolesAllowed;
import org.springframework.data.domain.PageRequest;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/** CU17 Facturas: lista, emitir (pedido pagado) y anular con motivo. */
@Route(value = "facturas", layout = MainLayout.class)
@PageTitle("Facturas | CRECONF")
@RolesAllowed({Roles.ADMINISTRADOR, Roles.ASESOR})
public class FacturasView extends VerticalLayout {

    private final FacturaService facturas;
    private final PedidoService pedidos;
    private final Grid<FacturaResponse> grid = new Grid<>();

    public FacturasView(FacturaService facturas, PedidoService pedidos, ExportacionService exportacion,
                        UsuarioActual usuario) {
        this.facturas = facturas;
        this.pedidos = pedidos;
        setSizeFull();

        grid.addColumn(FacturaResponse::nroFactura).setHeader("Nº factura").setAutoWidth(true).setFlexGrow(0);
        grid.addComponentColumn(this::enlacePedido).setHeader("Pedido").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(FacturaResponse::nitRazonSocial).setHeader("NIT / razón social").setFlexGrow(2);
        grid.addColumn(f -> Formatos.bs(f.montoTotal())).setHeader("Monto").setAutoWidth(true).setFlexGrow(0);
        var emision = grid.addColumn(f -> Formatos.fechaHora(f.fechaEmision())).setHeader("Emisión").setAutoWidth(true).setFlexGrow(0);
        grid.addComponentColumn(f -> Estados.factura(f.estado())).setHeader("Estado").setAutoWidth(true).setFlexGrow(0);
        Ui.anchoAcciones(grid.addComponentColumn(f -> Ui.acciones(acciones(f))).setHeader("Acciones"), 2);
        Ui.lista(grid).setSizeFull();
        Responsivo.soloPc(emision);
        Responsivo.tarjetas(grid, f -> new Tarjeta(f.nroFactura())
                .subtitulo(f.nitRazonSocial())
                .etiquetas(Estados.factura(f.estado()))
                .dato("Pedido", enlacePedido(f))
                .dato("Monto", Formatos.bs(f.montoTotal()))
                .dato("Emisión", Formatos.fechaHora(f.fechaEmision()))
                .nota(detalle(f))
                .acciones(acciones(f)));
        grid.setTooltipGenerator(FacturasView::detalle);
        grid.setEmptyStateText("Sin facturas emitidas.");

        add(Ui.encabezado("Facturas", Descargas.botones(exportacion, usuario, this::tabla), Ui.primario("Emitir factura", VaadinIcon.FILE_ADD,
                        e -> FacturaDialogos.emitir(facturas, null, pagadosSinFactura(), this::refrescar))),
                Ui.ayuda("Una sola factura emitida por pedido. Para corregirla se anula con motivo y se emite otra. "
                        + "El CUF o el motivo de anulación se ven al pasar el mouse sobre la fila (en el celular, en la tarjeta)."),
                grid);
        refrescar();
    }

    private Button enlacePedido(FacturaResponse f) {
        Button b = new Button(f.nroHoja(), e -> getUI().ifPresent(ui -> ui.navigate(PedidoDetalleView.class,
                new RouteParameters("id", String.valueOf(f.idPedido())))));
        b.addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE);
        return b;
    }

    /** CUF de la factura emitida, o cuando y por que se anulo. */
    private static String detalle(FacturaResponse f) {
        return f.estado() == EstadoFactura.ANULADA
                ? "Anulada el " + Formatos.fechaHora(f.fechaAnulacion()) + ": " + f.motivoAnulacion()
                : "CUF " + f.cuf();
    }

    private List<Accion> acciones(FacturaResponse f) {
        Accion ver = Accion.de(VaadinIcon.PRINT, "Ver e imprimir", () -> FacturaDialogos.ver(f));
        return f.estado() == EstadoFactura.EMITIDA
                ? List.of(ver, Accion.de(VaadinIcon.BAN, "Anular", () -> FacturaDialogos.anular(facturas, f, this::refrescar)).peligro())
                : List.of(ver);
    }

    private void refrescar() {
        grid.setItems(q -> facturas.listar(PageRequest.of(q.getPage(), q.getPageSize())).stream());
    }

    /** Todas las facturas (emitidas y anuladas), las mas recientes primero, para el contador. */
    private Exportacion.Tabla tabla() {
        List<FacturaResponse> todas = facturas.listar(PageRequest.of(0, ExportacionService.MAX_FILAS_XLSX + 1)).getContent();
        return new Exportacion.Tabla("Facturas", todas.size() + " facturas",
                List.of(Exportacion.Columna.texto("Nº factura"), Exportacion.Columna.texto("Pedido"),
                        Exportacion.Columna.texto("NIT / razón social"), Exportacion.Columna.dinero("Monto"),
                        Exportacion.Columna.texto("Moneda"), Exportacion.Columna.fechaHora("Emisión"),
                        Exportacion.Columna.texto("Estado"), Exportacion.Columna.texto("CUF"),
                        Exportacion.Columna.fechaHora("Anulada el"), Exportacion.Columna.texto("Motivo de anulación")),
                todas.stream().map(f -> java.util.Arrays.<Object>asList(f.nroFactura(), f.nroHoja(), f.nitRazonSocial(),
                        f.montoTotal(), f.moneda(), f.fechaEmision(), f.estado().getValorBd(), f.cuf(),
                        f.fechaAnulacion(), f.motivoAnulacion())).toList());
    }

    /** Sugerencias para el combo: pedidos pagados, no cancelados. El backend valida de nuevo al emitir. */
    private List<PedidoResumenResponse> pagadosSinFactura() {
        // Rendimiento: las facturas emitidas se piden UNA vez (antes: una consulta por cada pedido pagado)
        Set<Integer> conFactura = facturas.listar(PageRequest.of(0, ExportacionService.MAX_FILAS_XLSX)).stream()
                .filter(f -> f.estado() == EstadoFactura.EMITIDA)
                .map(FacturaResponse::idPedido)
                .collect(Collectors.toSet());
        return pedidos.buscar(null, null, false, PageRequest.of(0, 500)).stream()
                .filter(p -> p.estadoPago() == EstadoPago.PAGADO_TOTAL && p.estadoPedido() != EstadoPedido.CANCELADO)
                .filter(p -> !conFactura.contains(p.idPedido()))
                .toList();
    }
}
