package com.creconf.frontend.views.inventario;

import com.creconf.backend.dto.InsumoRequest;
import com.creconf.backend.dto.InsumoResponse;
import com.creconf.backend.seguridad.Roles;
import com.creconf.backend.service.InsumoService;
import com.creconf.backend.service.InventarioService;
import com.creconf.frontend.seguridad.UsuarioActual;
import com.creconf.frontend.views.Formatos;
import com.creconf.frontend.views.MainLayout;
import com.creconf.frontend.views.comunes.*;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.BigDecimalField;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.value.ValueChangeMode;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.QueryParameters;
import com.vaadin.flow.router.Route;
import jakarta.annotation.security.RolesAllowed;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * CU13 Gestionar insumos: catalogo con semaforo de stock (verde normal, ambar
 * bajo el minimo, rojo agotado). Las existencias solo cambian con movimientos.
 */
@Route(value = "insumos", layout = MainLayout.class)
@PageTitle("Insumos | CRECONF")
@RolesAllowed({Roles.ADMINISTRADOR, Roles.ALMACEN})
public class InsumosView extends VerticalLayout {

    private static final String TODOS = "Todos";

    private final InsumoService insumos;
    private final InventarioService inventario;
    private final UsuarioActual usuarioActual;
    private final Grid<InsumoResponse> grid = new Grid<>();
    private final TextField buscar = Ui.busqueda("Buscar por SKU o nombre…", this::filtrar);
    private final Select<String> categoria = new Select<>();
    private final Select<String> stock = new Select<>();
    private List<InsumoResponse> todos = List.of();

    public InsumosView(InsumoService insumos, InventarioService inventario, UsuarioActual usuarioActual) {
        this.insumos = insumos;
        this.inventario = inventario;
        this.usuarioActual = usuarioActual;
        setSizeFull();

        categoria.setLabel("Categoría");
        categoria.addValueChangeListener(e -> filtrar());
        stock.setLabel("Stock");
        stock.setItems(TODOS, "Normal", "Bajo", "Agotado");
        stock.setValue(TODOS);
        stock.addValueChangeListener(e -> filtrar());

        grid.addColumn(InsumoResponse::codigoSku).setHeader("SKU").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(InsumoResponse::nombre).setHeader("Insumo").setFlexGrow(2);
        grid.addColumn(InsumoResponse::categoria).setHeader("Categoría").setFlexGrow(1);
        var unidad = grid.addColumn(InsumoResponse::unidadMedida).setHeader("Unidad").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(i -> i.existenciasActuales().stripTrailingZeros().toPlainString()).setHeader("Existencias").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(i -> i.stockMinimo().stripTrailingZeros().toPlainString()).setHeader("Mínimo").setAutoWidth(true).setFlexGrow(0);
        grid.addComponentColumn(i -> Estados.stock(i.existenciasActuales(), i.stockMinimo())).setHeader("Estado de stock").setAutoWidth(true).setFlexGrow(0);
        var actualizado = grid.addColumn(i -> Formatos.fechaHora(i.ultimaActualizacion())).setHeader("Actualizado").setAutoWidth(true).setFlexGrow(0);
        Ui.anchoAcciones(grid.addComponentColumn(i -> Ui.acciones(acciones(i))).setHeader("Acciones"), 3);
        Ui.lista(grid).setSizeFull();
        Responsivo.soloPc(unidad, actualizado);
        Responsivo.tarjetas(grid, i -> new Tarjeta(i.nombre())
                .subtitulo(i.codigoSku() + " · " + i.categoria())
                .etiquetas(Estados.stock(i.existenciasActuales(), i.stockMinimo()))
                .dato("Existencias", i.existenciasActuales().stripTrailingZeros().toPlainString() + " " + i.unidadMedida())
                .dato("Mínimo", i.stockMinimo().stripTrailingZeros().toPlainString() + " " + i.unidadMedida())
                .dato("Actualizado", Formatos.fechaHora(i.ultimaActualizacion()))
                .acciones(acciones(i)));

        add(Ui.encabezado("Insumos", Ui.primario("Nuevo insumo", VaadinIcon.PLUS, e -> abrir(null))),
                Ui.filtros(buscar, categoria, stock),
                grid);
        refrescar();
    }

    private List<Accion> acciones(InsumoResponse i) {
        return List.of(
                Accion.de(VaadinIcon.EDIT, "Editar", () -> abrir(i)),
                Accion.de(VaadinIcon.LIST_OL, "Ver kardex", () -> getUI().ifPresent(ui -> ui.navigate(KardexView.class,
                        QueryParameters.simple(Map.of("insumo", String.valueOf(i.idInsumo())))))),
                Accion.de(VaadinIcon.EXCHANGE, "Ajuste manual", () -> KardexView.ajustar(inventario, usuarioActual, i, this::refrescar)));
    }

    private void refrescar() {
        todos = insumos.listar(PageRequest.of(0, 1000)).getContent();
        String actual = categoria.getValue();
        List<String> categorias = new java.util.ArrayList<>(List.of(TODOS));
        todos.stream().map(InsumoResponse::categoria).distinct().sorted().forEach(categorias::add);
        categoria.setItems(categorias);
        categoria.setValue(actual != null && categorias.contains(actual) ? actual : TODOS);
        filtrar();
    }

    /** Filtro de lo que se muestra (no es regla de negocio: el semaforo usa los datos del servicio). */
    private void filtrar() {
        String texto = buscar.getValue().trim().toLowerCase(Locale.ROOT);
        grid.setItems(todos.stream()
                .filter(i -> texto.isEmpty() || i.codigoSku().toLowerCase(Locale.ROOT).contains(texto)
                        || i.nombre().toLowerCase(Locale.ROOT).contains(texto))
                .filter(i -> categoria.getValue() == null || TODOS.equals(categoria.getValue())
                        || categoria.getValue().equals(i.categoria()))
                .filter(i -> TODOS.equals(stock.getValue())
                        || stock.getValue().equals(Estados.stock(i.existenciasActuales(), i.stockMinimo()).getText()))
                .toList());
    }

    private void abrir(InsumoResponse existente) {
        TextField sku = new TextField("Código SKU");
        TextField nombre = new TextField("Nombre");
        var cat = Selectores.abierta("Categoría", Selectores.CATEGORIAS_INSUMO);
        var unidad = Selectores.abierta("Unidad de medida", Selectores.UNIDADES);
        BigDecimalField inicial = new BigDecimalField("Stock inicial");
        BigDecimalField minimo = new BigDecimalField("Stock mínimo");
        TextArea detalles = new TextArea("Detalles");

        FormularioDto<InsumoRequest> binder = new FormularioDto<>(InsumoRequest.class);
        binder.enlazar(sku, "codigoSku");
        binder.enlazar(nombre, "nombre");
        binder.enlazar(cat, "categoria");
        binder.enlazar(unidad, "unidadMedida");
        binder.enlazar(inicial, "stockInicial");
        binder.enlazar(minimo, "stockMinimo");
        binder.enlazar(detalles, "detalles");

        if (existente != null) {
            binder.readRecord(new InsumoRequest(existente.codigoSku(), existente.nombre(), existente.categoria(),
                    existente.unidadMedida(), existente.existenciasActuales(), existente.stockMinimo(), null));
            sku.setReadOnly(true);
            inicial.setReadOnly(true);
            inicial.setLabel("Existencias actuales");
            inicial.setHelperText("Solo cambian con compras, consumos o ajustes (kardex).");
        } else {
            inicial.setValue(BigDecimal.ZERO);
            minimo.setValue(BigDecimal.ZERO);
        }

        FormLayout form = new FormLayout(sku, nombre, cat, unidad, inicial, minimo, detalles);
        Ui.columnas(form, 2);
        form.setColspan(detalles, 2);

        Ui.dialogo(existente == null ? "Nuevo insumo" : "Editar insumo", form, "Guardar insumo", () -> {
            InsumoRequest datos = binder.writeRecord();
            InsumoResponse r = existente == null ? insumos.crear(datos) : insumos.actualizarDatos(existente.idInsumo(), datos);
            Ui.exito("Insumo «" + r.nombre() + "» guardado");
            refrescar();
        });
    }
}
