package com.creconf.frontend.views.inventario;

import com.creconf.backend.dto.PedidoResumenResponse;
import com.creconf.backend.dto.ProductoResponse;
import com.creconf.backend.dto.StockProductoRequest;
import com.creconf.backend.dto.StockProductoResponse;
import com.creconf.backend.entity.EstadoPedido;
import com.creconf.backend.entity.TipoAlmacen;
import com.creconf.backend.seguridad.Roles;
import com.creconf.backend.service.PedidoService;
import com.creconf.backend.service.ProductoService;
import com.creconf.backend.service.StockProductoService;
import com.creconf.frontend.views.Formatos;
import com.creconf.frontend.views.MainLayout;
import com.creconf.frontend.views.comunes.*;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.BigDecimalField;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import jakarta.annotation.security.RolesAllowed;
import org.springframework.data.domain.PageRequest;

import java.util.ArrayList;
import java.util.List;

/** CU26 Stock de producto terminado: sobrantes de produccion, muestras y remates. */
@Route(value = "stock-productos", layout = MainLayout.class)
@PageTitle("Stock de productos | CRECONF")
@RolesAllowed({Roles.ADMINISTRADOR, Roles.ALMACEN})
public class StockProductoView extends VerticalLayout {

    private final StockProductoService stock;
    private final Grid<StockProductoResponse> grid = new Grid<>();
    private final Select<TipoAlmacen> tipo = new Select<>();

    public StockProductoView(StockProductoService stock, ProductoService productos, PedidoService pedidos) {
        this.stock = stock;
        setSizeFull();

        tipo.setLabel("Tipo");
        tipo.setItems(TipoAlmacen.values());
        tipo.setEmptySelectionAllowed(true);
        tipo.setEmptySelectionCaption("Todos");
        tipo.setItemLabelGenerator(t -> t == null ? "Todos" : t.getValorBd());
        tipo.addValueChangeListener(e -> refrescar());

        grid.addColumn(StockProductoResponse::nombreProducto).setHeader("Producto").setFlexGrow(2);
        grid.addColumn(s -> s.tipoAlmacen().getValorBd()).setHeader("Tipo").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(StockProductoResponse::cantidad).setHeader("Cantidad").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(s -> s.nroHojaPedidoOrigen() == null ? "—" : s.nroHojaPedidoOrigen()).setHeader("Pedido de origen").setAutoWidth(true).setFlexGrow(0);
        var personalizado = grid.addColumn(s -> s.estaPersonalizado() ? "Sí" : "No").setHeader("Personalizado").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(s -> s.precioRemate() == null ? "" : Formatos.bs(s.precioRemate())).setHeader("Precio remate").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(StockProductoResponse::ubicacionAlmacen).setHeader("Ubicación").setFlexGrow(1);
        var ingreso = grid.addColumn(s -> Formatos.fechaHora(s.fechaIngreso())).setHeader("Ingreso").setAutoWidth(true).setFlexGrow(0);
        Ui.anchoAcciones(grid.addComponentColumn(s -> Ui.acciones(acciones(s))), 1);
        Ui.lista(grid).setSizeFull();
        Responsivo.soloPc(personalizado, ingreso);
        Responsivo.tarjetas(grid, s -> new Tarjeta(s.nombreProducto())
                .subtitulo(s.tipoAlmacen().getValorBd())
                .dato("Cantidad", String.valueOf(s.cantidad()))
                .dato("Pedido de origen", s.nroHojaPedidoOrigen())
                .dato("Personalizado", s.estaPersonalizado() ? "Sí" : "No")
                .dato("Precio remate", s.precioRemate() == null ? null : Formatos.bs(s.precioRemate()))
                .dato("Ubicación", s.ubicacionAlmacen())
                .dato("Ingreso", Formatos.fechaHora(s.fechaIngreso()))
                .nota(s.motivoIngreso())
                .acciones(acciones(s)));
        grid.setTooltipGenerator(StockProductoResponse::motivoIngreso);
        grid.setEmptyStateText("No hay prendas terminadas en almacén.");

        add(Ui.encabezado("Stock de producto terminado",
                        Ui.primario("Registrar ingreso", VaadinIcon.PLUS, e -> registrar(productos, pedidos))),
                Ui.filtros(tipo), grid);
        refrescar();
    }

    private List<Accion> acciones(StockProductoResponse s) {
        return List.of(Accion.de(VaadinIcon.SIGN_OUT, "Retirar unidades", () -> retirar(s)));
    }

    private void refrescar() {
        grid.setItems(stock.listar(tipo.getValue()));
    }

    private void registrar(ProductoService productos, PedidoService pedidos) {
        ComboBox<ProductoResponse> producto = Selectores.producto(productos, "Producto");
        producto.setRequiredIndicatorVisible(true);
        Select<TipoAlmacen> tipoIngreso = new Select<>();
        tipoIngreso.setLabel("Tipo");
        tipoIngreso.setItems(TipoAlmacen.values());
        tipoIngreso.setItemLabelGenerator(TipoAlmacen::getValorBd);
        ComboBox<PedidoResumenResponse> pedido = new ComboBox<>("Pedido de origen");
        List<PedidoResumenResponse> terminados = new ArrayList<>();
        for (EstadoPedido e : List.of(EstadoPedido.LISTO_PARA_DESPACHO, EstadoPedido.ENTREGADO)) {
            terminados.addAll(pedidos.buscar(e, null, false, PageRequest.of(0, 200)).getContent());
        }
        pedido.setItems(terminados);
        pedido.setItemLabelGenerator(p -> p.nroHoja() + " · " + p.nombreCliente());
        pedido.setClearButtonVisible(true);
        pedido.setHelperText("Obligatorio para un sobrante de producción.");
        IntegerField cantidad = new IntegerField("Cantidad");
        cantidad.setMin(1);
        cantidad.setValue(1);
        Checkbox personalizado = new Checkbox("Tiene nombre/dorsal personalizado");
        BigDecimalField remate = new BigDecimalField("Precio de remate Bs (opcional)");
        TextField ubicacion = new TextField("Ubicación en almacén");
        TextField motivo = new TextField("Motivo del ingreso");

        FormularioDto<StockProductoRequest> binder = new FormularioDto<>(StockProductoRequest.class);
        binder.enlazar(tipoIngreso, "tipoAlmacen");
        binder.enlazar(cantidad, "cantidad");
        binder.enlazar(remate, "precioRemate");
        binder.enlazar(ubicacion, "ubicacionAlmacen");
        tipoIngreso.setValue(TipoAlmacen.SOBRANTE_PRODUCCION);

        FormLayout form = new FormLayout(producto, tipoIngreso, pedido, cantidad, remate, ubicacion, motivo, personalizado);
        Ui.columnas(form, 2);
        form.setColspan(motivo, 2);
        Ui.dialogo("Ingreso de producto terminado", form, "Registrar", () -> {
            producto.setInvalid(producto.getValue() == null);
            if (!binder.valido() || producto.isInvalid()) {
                throw Ui.incompleto();
            }
            StockProductoResponse r = stock.registrar(new StockProductoRequest(producto.getValue().idProducto(),
                    pedido.getValue() == null ? null : pedido.getValue().idPedido(), tipoIngreso.getValue(),
                    cantidad.getValue(), personalizado.getValue(), remate.getValue(),
                    ubicacion.getValue().isBlank() ? null : ubicacion.getValue().trim(),
                    motivo.getValue().isBlank() ? null : motivo.getValue().trim()));
            Ui.exito(r.cantidad() + " × " + r.nombreProducto() + " ingresadas al almacén");
            refrescar();
        });
    }

    private void retirar(StockProductoResponse s) {
        IntegerField cantidad = new IntegerField("Unidades a retirar");
        cantidad.setMin(1);
        cantidad.setMax(s.cantidad());
        cantidad.setValue(1);
        cantidad.setHelperText("Hay " + s.cantidad());
        cantidad.setStepButtonsVisible(true);
        Ui.dialogo("Retirar · " + s.nombreProducto(), cantidad, "Retirar", () -> {
            if (cantidad.getValue() == null || cantidad.getValue() < 1) {
                cantidad.setInvalid(true);
                throw Ui.incompleto();
            }
            stock.retirar(s.idStockProducto(), cantidad.getValue());
            Ui.exito(cantidad.getValue() == 1 ? "Se retiró 1 unidad" : "Se retiraron " + cantidad.getValue() + " unidades");
            refrescar();
        });
    }
}
