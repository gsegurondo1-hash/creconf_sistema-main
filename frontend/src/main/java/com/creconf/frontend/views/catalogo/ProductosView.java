package com.creconf.frontend.views.catalogo;

import com.creconf.backend.dto.ProductoResponse;
import com.creconf.backend.seguridad.Roles;
import com.creconf.backend.service.ProductoService;
import com.creconf.backend.service.TipoProductoService;
import com.creconf.frontend.views.Formatos;
import com.creconf.frontend.views.MainLayout;
import com.creconf.frontend.views.comunes.*;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.value.ValueChangeMode;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouteParameters;
import jakarta.annotation.security.RolesAllowed;
import org.springframework.data.domain.PageRequest;

/** CU10 Gestionar productos de las dos marcas (CRECONF y STRIVO): lista por nombre, codigo, marca y linea; clic abre la ficha. */
@Route(value = "productos", layout = MainLayout.class)
@PageTitle("Productos | CRECONF")
@RolesAllowed({Roles.ADMINISTRADOR})
public class ProductosView extends VerticalLayout {

    private final ProductoService productos;
    private final Grid<ProductoResponse> grid = new Grid<>();
    private final TextField buscar = Ui.busqueda("Buscar producto…", this::refrescar);
    private final Select<String> marca = new Select<>();
    private final Select<String> linea = new Select<>();

    public ProductosView(ProductoService productos, TipoProductoService tipos) {
        this.productos = productos;
        setSizeFull();

        marca.setLabel("Marca");
        marca.setItems("CRECONF", "STRIVO");
        marca.setEmptySelectionAllowed(true);
        marca.setEmptySelectionCaption("Todas");
        marca.addValueChangeListener(e -> refrescar());
        linea.setLabel("Línea");
        linea.setItems(Selectores.LINEAS);
        linea.setEmptySelectionAllowed(true);
        linea.setEmptySelectionCaption("Todas");
        linea.addValueChangeListener(e -> refrescar());

        var codigo = grid.addColumn(p -> p.codigo() == null ? "" : p.codigo()).setHeader("Código").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(ProductoResponse::nombre).setHeader("Producto").setFlexGrow(2);
        grid.addComponentColumn(ProductosView::marca).setHeader("Marca").setAutoWidth(true).setFlexGrow(0);
        var venta = grid.addColumn(ProductoResponse::venta).setHeader("Se vende").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(ProductoResponse::nombreTipoProducto).setHeader("Tipo").setFlexGrow(1);
        grid.addColumn(p -> p.linea() == null ? "—" : p.linea()).setHeader("Línea").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(p -> Formatos.bs(p.precioBase())).setHeader("Precio base").setAutoWidth(true).setFlexGrow(0);
        var descripcion = grid.addColumn(ProductoResponse::descripcion).setHeader("Descripción").setFlexGrow(2);
        Ui.lista(grid).setSizeFull();
        Responsivo.soloPc(descripcion, codigo, venta);
        Responsivo.tarjetas(grid, p -> new Tarjeta(p.nombreConCodigo())
                .subtitulo(p.nombreTipoProducto() + (p.linea() == null ? "" : " · " + p.linea()) + " · " + p.venta())
                .etiquetas(marca(p))
                .dato("Precio base", Formatos.bs(p.precioBase()))
                .nota(p.descripcion()));
        grid.addItemClickListener(e -> abrirFicha(e.getItem().idProducto()));

        add(Ui.encabezado("Productos", Ui.primario("Nuevo producto", VaadinIcon.PLUS,
                        e -> ProductoFichaView.dialogoProducto(productos, tipos, null, p -> abrirFicha(p.idProducto())))),
                Ui.filtros(buscar, marca, linea, Ui.ayuda("Elige un producto para ver y editar sus variantes (talla/color).")),
                grid);
        refrescar();
    }

    /** STRIVO es una marca aparte: se distingue en todas las listas. */
    static com.vaadin.flow.component.html.Span marca(ProductoResponse p) {
        return Ui.etiqueta(p.marca(), "STRIVO".equals(p.marca()) ? Ui.Tono.INFO : Ui.Tono.NEUTRO);
    }

    private void abrirFicha(Integer idProducto) {
        getUI().ifPresent(ui -> ui.navigate(ProductoFichaView.class, new RouteParameters("id", String.valueOf(idProducto))));
    }

    private void refrescar() {
        String texto = buscar.getValue().trim();
        String l = linea.getValue();
        String m = marca.getValue();
        grid.setItems(q -> productos.buscar(texto, m, PageRequest.of(q.getPage(), q.getPageSize())).stream()
                .filter(p -> l == null || l.equals(p.linea())));
    }
}
