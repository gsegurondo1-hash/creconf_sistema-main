package com.creconf.frontend.views.inventario;

import com.creconf.backend.dto.CompraResponse;
import com.creconf.backend.dto.DetalleCompraResponse;
import com.creconf.backend.entity.Proveedor;
import com.creconf.backend.seguridad.Roles;
import com.creconf.backend.service.CompraService;
import com.creconf.backend.service.InsumoService;
import com.creconf.backend.service.ProveedorService;
import com.creconf.frontend.seguridad.UsuarioActual;
import com.creconf.frontend.views.Formatos;
import com.creconf.frontend.views.MainLayout;
import com.creconf.frontend.views.comunes.*;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.data.renderer.ComponentRenderer;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import jakarta.annotation.security.RolesAllowed;
import org.springframework.data.domain.PageRequest;

import java.util.List;

/** CU24 Gestionar compras: historial (filtrable por proveedor) y nueva compra. */
@Route(value = "compras", layout = MainLayout.class)
@PageTitle("Compras | CRECONF")
@RolesAllowed({Roles.ADMINISTRADOR, Roles.ALMACEN})
public class ComprasView extends VerticalLayout {

    private final CompraService compras;
    private final Grid<CompraResponse> grid = new Grid<>();
    private final ComboBox<Proveedor> proveedor;

    public ComprasView(CompraService compras, ProveedorService proveedores, InsumoService insumos, UsuarioActual usuarioActual) {
        this.compras = compras;
        setSizeFull();

        proveedor = Selectores.proveedor(proveedores, "Proveedor");
        proveedor.setClearButtonVisible(true);
        proveedor.setPlaceholder("Todos");
        proveedor.addValueChangeListener(e -> refrescar());

        grid.addColumn(c -> Formatos.fechaHora(c.fechaCompra())).setHeader("Fecha").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(CompraResponse::nombreProveedor).setHeader("Proveedor").setFlexGrow(2);
        grid.addColumn(CompraResponse::referenciaFactura).setHeader("Factura").setAutoWidth(true).setFlexGrow(0);
        var detalle = grid.addColumn(c -> c.detalles().size() + " insumos").setHeader("Detalle").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(ComprasView::total).setHeader("Total").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(c -> Formatos.bs(c.totalEnBolivianos())).setHeader("Total en Bs").setAutoWidth(true).setFlexGrow(0);
        var registro = grid.addColumn(CompraResponse::nombreUsuarioRegistra).setHeader("Registró").setAutoWidth(true).setFlexGrow(0);
        grid.setItemDetailsRenderer(new ComponentRenderer<>(c -> {
            Grid<DetalleCompraResponse> d = new Grid<>();
            d.addColumn(x -> x.codigoSku() + " · " + x.nombreInsumo()).setHeader("Insumo").setFlexGrow(2);
            d.addColumn(x -> x.cantidad().stripTrailingZeros().toPlainString() + " " + x.unidadMedida()).setHeader("Cantidad").setAutoWidth(true);
            d.addColumn(x -> x.costoUnitario() + " " + c.moneda()).setHeader("Costo unit.").setAutoWidth(true);
            d.addColumn(x -> x.subtotal() + " " + c.moneda()).setHeader("Subtotal").setAutoWidth(true);
            d.setItems(c.detalles());
            d.setAllRowsVisible(true);
            Responsivo.tarjetas(d, x -> new Tarjeta(x.codigoSku() + " · " + x.nombreInsumo())
                    .dato("Cantidad", x.cantidad().stripTrailingZeros().toPlainString() + " " + x.unidadMedida())
                    .dato("Costo unit.", x.costoUnitario() + " " + c.moneda())
                    .dato("Subtotal", x.subtotal() + " " + c.moneda()));
            return d;
        }));
        Ui.lista(grid).setSizeFull();
        Responsivo.soloPc(detalle, registro);
        Responsivo.tarjetas(grid, c -> new Tarjeta(c.nombreProveedor())
                .subtitulo(Formatos.fechaHora(c.fechaCompra()))
                .dato("Factura", c.referenciaFactura())
                .dato("Insumos", String.valueOf(c.detalles().size()))
                .dato("Total", total(c))
                .dato("Total en Bs", Formatos.bs(c.totalEnBolivianos()))
                .dato("Registró", c.nombreUsuarioRegistra()));
        grid.setEmptyStateText("Sin compras registradas.");

        add(Ui.encabezado("Compras", Ui.primario("Nueva compra", VaadinIcon.PLUS,
                        e -> NuevaCompraDialogo.abrir(compras, proveedores, insumos, usuarioActual, List.of(), this::refrescar))),
                Ui.filtros(proveedor, Ui.ayuda("Elige una compra para ver sus insumos.")),
                grid);
        refrescar();
    }

    private static String total(CompraResponse c) {
        return c.totalCompra() + " " + c.moneda() + ("USD".equals(c.moneda()) ? " (TC " + c.tipoCambio() + ")" : "");
    }

    private void refrescar() {
        Proveedor p = proveedor.getValue();
        grid.setItems(q -> (p == null
                ? compras.listar(PageRequest.of(q.getPage(), q.getPageSize()))
                : compras.listarPorProveedor(p.getIdProveedor(), PageRequest.of(q.getPage(), q.getPageSize()))).stream());
    }
}
