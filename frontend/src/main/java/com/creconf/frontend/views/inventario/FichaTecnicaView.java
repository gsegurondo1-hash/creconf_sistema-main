package com.creconf.frontend.views.inventario;

import com.creconf.backend.dto.FichaTecnicaRequest;
import com.creconf.backend.dto.FichaTecnicaResponse;
import com.creconf.backend.dto.InsumoResponse;
import com.creconf.backend.dto.ProductoResponse;
import com.creconf.backend.seguridad.Roles;
import com.creconf.backend.service.FichaTecnicaService;
import com.creconf.backend.service.InsumoService;
import com.creconf.backend.service.ProductoService;
import com.creconf.frontend.views.MainLayout;
import com.creconf.frontend.views.comunes.*;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.BigDecimalField;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import jakarta.annotation.security.RolesAllowed;

import java.math.BigDecimal;
import java.util.List;

/**
 * CU21 Ficha tecnica: insumos y cantidad por prenda de cada producto, con su
 * merma. Al iniciar el Corte se descuenta del inventario segun esta ficha.
 */
@Route(value = "ficha-tecnica", layout = MainLayout.class)
@PageTitle("Ficha técnica | CRECONF")
@RolesAllowed({Roles.ADMINISTRADOR, Roles.ALMACEN, Roles.PRODUCCION})
public class FichaTecnicaView extends VerticalLayout implements BeforeEnterObserver {

    private final FichaTecnicaService fichas;
    private final ProductoService productos;
    private final InsumoService insumos;
    private final ComboBox<ProductoResponse> producto;
    private final Grid<FichaTecnicaResponse> grid = new Grid<>();

    public FichaTecnicaView(FichaTecnicaService fichas, ProductoService productos, InsumoService insumos) {
        this.fichas = fichas;
        this.productos = productos;
        this.insumos = insumos;
        setSizeFull();

        producto = Selectores.producto(productos, "Producto");
        producto.addClassName("filtro-ancho");
        producto.addValueChangeListener(e -> refrescar());

        grid.addColumn(f -> f.codigoSku() + " · " + f.nombreInsumo()).setHeader("Insumo").setFlexGrow(2);
        grid.addColumn(f -> num(f.cantidadEstimada()) + " " + f.unidadMedida()).setHeader("Por prenda").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(f -> num(f.mermaPermitidaPorcentaje()) + " %").setHeader("Merma").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(f -> num(f.cantidadConMerma()) + " " + f.unidadMedida()).setHeader("Con merma").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(FichaTecnicaResponse::observaciones).setHeader("Observaciones").setFlexGrow(1);
        Ui.anchoAcciones(grid.addComponentColumn(f -> Ui.acciones(acciones(f))), 1);
        Ui.lista(grid).setSizeFull();
        Responsivo.tarjetas(grid, f -> new Tarjeta(f.nombreInsumo())
                .subtitulo(f.codigoSku())
                .dato("Por prenda", num(f.cantidadEstimada()) + " " + f.unidadMedida())
                .dato("Merma", num(f.mermaPermitidaPorcentaje()) + " %")
                .dato("Con merma", num(f.cantidadConMerma()) + " " + f.unidadMedida())
                .nota(f.observaciones())
                .acciones(acciones(f)));
        grid.setEmptyStateText("Elige un producto. Sin ficha técnica, el Corte no descuenta material.");

        add(Ui.encabezado("Ficha técnica", Ui.primario("Agregar insumo", VaadinIcon.PLUS, e -> agregar())),
                Ui.filtros(producto, Ui.ayuda("Cantidad de cada insumo que lleva UNA prenda. Si el insumo ya está, se actualiza.")),
                grid);
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        event.getLocation().getQueryParameters().getSingleParameter("producto")
                .map(Integer::valueOf).map(productos::buscarPorId).ifPresent(producto::setValue);
    }

    private List<Accion> acciones(FichaTecnicaResponse f) {
        return List.of(Accion.de(VaadinIcon.TRASH, "Quitar de la ficha", () -> Ui.confirmar(
                "Quitar " + f.nombreInsumo(), "El Corte de este producto ya no descontará este insumo.", "Quitar", () -> {
                    fichas.quitar(f.idFichaTecnica());
                    Ui.exito("Insumo quitado de la ficha");
                    refrescar();
                })).peligro());
    }

    private void refrescar() {
        grid.setItems(producto.getValue() == null ? List.of() : fichas.listarPorProducto(producto.getValue().idProducto()));
    }

    private void agregar() {
        if (producto.getValue() == null) {
            Ui.aviso("Primero elige el producto.");
            return;
        }
        ComboBox<InsumoResponse> insumo = Selectores.insumo(insumos, "Insumo");
        insumo.setRequiredIndicatorVisible(true);
        BigDecimalField cantidad = new BigDecimalField("Cantidad por prenda");
        BigDecimalField merma = new BigDecimalField("Merma permitida (%)");
        merma.setValue(new BigDecimal("5"));
        TextField obs = new TextField("Observaciones");

        FormularioDto<FichaTecnicaRequest> binder = new FormularioDto<>(FichaTecnicaRequest.class);
        binder.enlazar(cantidad, "cantidadEstimada");
        binder.enlazar(merma, "mermaPermitidaPorcentaje");
        binder.enlazar(obs, "observaciones");

        FormLayout form = new FormLayout(insumo, cantidad, merma, obs);
        form.setColspan(insumo, 2);
        Ui.dialogo("Ficha técnica · " + producto.getValue().nombre(), form, "Guardar", () -> {
            insumo.setInvalid(insumo.getValue() == null);
            if (!binder.valido() || insumo.isInvalid()) {
                throw Ui.incompleto();
            }
            fichas.definir(new FichaTecnicaRequest(producto.getValue().idProducto(), insumo.getValue().idInsumo(),
                    cantidad.getValue(), merma.getValue(), obs.getValue().isBlank() ? null : obs.getValue().trim()));
            Ui.exito("Ficha técnica actualizada");
            refrescar();
        });
    }

    private static String num(BigDecimal v) {
        return v == null ? "" : v.stripTrailingZeros().toPlainString();
    }
}
