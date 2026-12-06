package com.creconf.frontend.views.catalogo;

import com.creconf.backend.dto.ProductoRequest;
import com.creconf.backend.dto.ProductoResponse;
import com.creconf.backend.dto.VarianteProductoRequest;
import com.creconf.backend.entity.TipoProducto;
import com.creconf.backend.entity.VarianteProducto;
import com.creconf.backend.seguridad.Roles;
import com.creconf.backend.service.ProductoService;
import com.creconf.backend.service.TipoProductoService;
import com.creconf.backend.service.VarianteProductoService;
import com.creconf.frontend.views.Formatos;
import com.creconf.frontend.views.MainLayout;
import com.creconf.frontend.views.comunes.*;
import com.creconf.frontend.views.inventario.FichaTecnicaView;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.BigDecimalField;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.QueryParameters;
import com.vaadin.flow.router.Route;
import jakarta.annotation.security.RolesAllowed;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** CU10/CU11 Ficha del producto: sus datos y sus variantes por talla y color. */
@Route(value = "productos/:id(\\d+)", layout = MainLayout.class)
@PageTitle("Producto | CRECONF")
@RolesAllowed({Roles.ADMINISTRADOR})
public class ProductoFichaView extends VerticalLayout implements BeforeEnterObserver {

    private final ProductoService productos;
    private final TipoProductoService tipos;
    private final VarianteProductoService variantes;
    private Integer idProducto;

    public ProductoFichaView(ProductoService productos, TipoProductoService tipos, VarianteProductoService variantes) {
        this.productos = productos;
        this.tipos = tipos;
        this.variantes = variantes;
        setWidthFull();
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        idProducto = event.getRouteParameters().getInteger("id").orElseThrow();
        cargar();
    }

    private void cargar() {
        ProductoResponse p = productos.buscarPorId(idProducto);
        removeAll();

        Button volver = Ui.icono(VaadinIcon.ARROW_LEFT, "Volver a productos",
                e -> getUI().ifPresent(ui -> ui.navigate(ProductosView.class)));
        var encabezado = Ui.encabezado("Producto: " + p.nombre(),
                Ui.secundario("Ficha técnica", VaadinIcon.CLIPBOARD_TEXT, e -> getUI().ifPresent(ui -> ui.navigate(
                        FichaTecnicaView.class, QueryParameters.simple(Map.of("producto", String.valueOf(idProducto)))))),
                Ui.secundario("Editar datos", VaadinIcon.EDIT, e -> dialogoProducto(productos, tipos, p, x -> cargar())),
                Ui.secundario("Deshabilitar", VaadinIcon.BAN, e -> Ui.confirmar("Deshabilitar «" + p.nombre() + "»",
                        "El producto dejará de venderse (no aparecerá en pedidos ni proformas nuevos).", "Deshabilitar", () -> {
                            productos.deshabilitar(idProducto);
                            Ui.exito("Producto deshabilitado");
                            getUI().ifPresent(ui -> ui.navigate(ProductosView.class));
                        })));
        encabezado.addComponentAsFirst(volver);

        Grid<VarianteProducto> grid = new Grid<>();
        grid.addColumn(VarianteProducto::getTalla).setHeader("Talla").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(VarianteProducto::getColorBase).setHeader("Color base").setFlexGrow(1);
        grid.addColumn(v -> Formatos.bs(v.getSobreprecio())).setHeader("Sobreprecio").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(v -> Formatos.bs(p.precioBase().add(v.getSobreprecio()))).setHeader("Precio final").setAutoWidth(true).setFlexGrow(0);
        grid.addComponentColumn(v -> Estados.habilitado(Boolean.TRUE.equals(v.getHabilitado()))).setHeader("Estado").setAutoWidth(true).setFlexGrow(0);
        Ui.anchoAcciones(grid.addComponentColumn(v -> Ui.acciones(acciones(v))).setHeader("Acciones"), 1);
        grid.setItems(variantes.listarPorProducto(idProducto));
        Ui.lista(grid).setAllRowsVisible(true);
        Responsivo.tarjetas(grid, v -> new Tarjeta(v.getTalla() + " · " + v.getColorBase())
                .etiquetas(Estados.habilitado(Boolean.TRUE.equals(v.getHabilitado())))
                .dato("Sobreprecio", Formatos.bs(v.getSobreprecio()))
                .dato("Precio final", Formatos.bs(p.precioBase().add(v.getSobreprecio())))
                .acciones(acciones(v)));
        grid.setEmptyStateText("Sin variantes: agrega al menos una talla para poder venderlo.");

        add(encabezado,
                Ui.ficha(Ui.dato("Marca", ProductosView.marca(p)), Ui.dato("Código", p.codigo() == null ? "—" : p.codigo()),
                        Ui.dato("Tipo", p.nombreTipoProducto()), Ui.dato("Línea", p.linea() == null ? "—" : p.linea()),
                        Ui.dato("Se vende", p.venta()), Ui.dato("Colección", p.coleccion() == null ? "—" : p.coleccion()),
                        Ui.dato("Precio base", Formatos.bs(p.precioBase())), Ui.dato("Estado", Estados.habilitado(p.habilitado()))),
                Ui.dato("Descripción", p.descripcion()),
                Ui.encabezado("Precios por talla"),
                Ui.ayuda("Un precio distinto por talla para todos sus colores: por ejemplo tallas de niño más baratas "
                        + "o 3XL/4XL con recargo. Se aplica solo en pedidos, proformas y ventas."),
                preciosPorTalla(p),
                Ui.encabezado("Variantes", Ui.primario("Nueva variante", VaadinIcon.PLUS, e -> nuevaVariante(p))),
                grid);
    }

    /** V19: precio de cada talla (precio base + ajuste); el Administrador lo cambia por talla. */
    private Grid<com.creconf.backend.dto.Productos.PrecioTalla> preciosPorTalla(ProductoResponse p) {
        Grid<com.creconf.backend.dto.Productos.PrecioTalla> g = new Grid<>();
        g.addColumn(com.creconf.backend.dto.Productos.PrecioTalla::talla).setHeader("Talla").setAutoWidth(true).setFlexGrow(0);
        g.addColumn(t -> Formatos.bs(t.precio())).setHeader("Precio").setAutoWidth(true).setFlexGrow(0);
        g.addColumn(t -> t.ajuste().signum() == 0 ? "Precio base"
                : (t.ajuste().signum() > 0 ? "+" : "−") + Formatos.bs(t.ajuste().abs()) + " sobre el base").setHeader("Ajuste").setFlexGrow(1);
        g.addColumn(t -> t.colores() + (t.colores() == 1 ? " color" : " colores") + (t.distintos() ? " (con precios distintos)" : ""))
                .setHeader("Colores").setFlexGrow(1);
        Ui.anchoAcciones(g.addComponentColumn(t -> Ui.acciones(List.of(
                Accion.de(VaadinIcon.EDIT, "Cambiar precio de la talla " + t.talla(), () -> cambiarPrecio(p, t))))).setHeader("Acciones"), 1);
        g.setItems(productos.preciosPorTalla(idProducto));
        Ui.lista(g).setAllRowsVisible(true);
        Responsivo.tarjetas(g, t -> new Tarjeta("Talla " + t.talla() + " · " + Formatos.bs(t.precio()))
                .subtitulo(t.ajuste().signum() == 0 ? "Precio base" : "Ajuste " + Formatos.bs(t.ajuste()))
                .acciones(List.of(Accion.de(VaadinIcon.EDIT, "Cambiar precio", () -> cambiarPrecio(p, t)))));
        g.setEmptyStateText("Agrega variantes (tallas) para fijar su precio.");
        return g;
    }

    private void cambiarPrecio(ProductoResponse p, com.creconf.backend.dto.Productos.PrecioTalla t) {
        BigDecimalField precio = new BigDecimalField("Precio de la talla " + t.talla() + " (Bs)");
        precio.setValue(t.precio());
        precio.setHelperText("Precio base " + Formatos.bs(p.precioBase()) + ". Vale para los " + t.colores()
                + (t.colores() == 1 ? " color" : " colores") + " de esta talla.");
        Ui.dialogo("Precio de la talla " + t.talla() + " · " + p.nombre(), precio, "Guardar precio", () -> {
            if (precio.getValue() == null) {
                precio.setInvalid(true);
                throw Ui.incompleto();
            }
            productos.fijarPrecioTalla(idProducto, t.talla(), precio.getValue());
            Ui.exito("Talla " + t.talla() + ": " + Formatos.bs(precio.getValue()));
            cargar();
        }).addClassName("dialogo-angosto");
    }

    private List<Accion> acciones(VarianteProducto v) {
        return Boolean.TRUE.equals(v.getHabilitado())
                ? List.of(Accion.de(VaadinIcon.BAN, "Deshabilitar variante", () -> {
                    variantes.deshabilitar(v.getIdVariante());
                    Ui.exito("Variante " + v.getTalla() + " deshabilitada");
                    cargar();
                }).peligro())
                : List.of();
    }

    private void nuevaVariante(ProductoResponse p) {
        TextField talla = new TextField("Talla");
        talla.setPlaceholder("S, M, L, XL, 12…");
        TextField color = new TextField("Color base");
        BigDecimalField sobreprecio = new BigDecimalField("Ajuste de la talla (Bs)");
        sobreprecio.setValue(BigDecimal.ZERO);
        sobreprecio.setHelperText("Se suma al precio base (" + Formatos.bs(p.precioBase()) + "). Negativo para tallas de niño (ej. -20).");

        FormularioDto<VarianteProductoRequest> binder = new FormularioDto<>(VarianteProductoRequest.class);
        binder.enlazar(talla, "talla");
        binder.enlazar(color, "colorBase");
        binder.enlazar(sobreprecio, "sobreprecio");
        Ui.dialogo("Nueva variante · " + p.nombre(), new FormLayout(talla, color, sobreprecio), "Guardar variante", () -> {
            if (!binder.valido()) {
                throw Ui.incompleto();
            }
            VarianteProducto v = variantes.crear(new VarianteProductoRequest(idProducto, talla.getValue().trim(),
                    color.getValue().trim(), sobreprecio.getValue()));
            Ui.exito("Variante " + v.getTalla() + " · " + v.getColorBase() + " creada");
            cargar();
        });
    }

    /** Alta/edicion del producto (tambien desde la lista). */
    static void dialogoProducto(ProductoService productos, TipoProductoService tipos, ProductoResponse existente,
                                Consumer<ProductoResponse> alGuardar) {
        ComboBox<TipoProducto> tipo = new ComboBox<>("Tipo de producto");
        tipo.setItems(tipos.listarHabilitados());
        tipo.setItemLabelGenerator(TipoProducto::getNombre);
        tipo.setRequiredIndicatorVisible(true);
        TextField nombre = new TextField("Nombre");
        Select<String> linea = new Select<>();
        linea.setLabel("Línea");
        linea.setItems(Selectores.LINEAS);
        linea.setEmptySelectionAllowed(true);
        linea.setEmptySelectionCaption("Sin línea");
        BigDecimalField precio = new BigDecimalField("Precio base (Bs)");
        TextArea descripcion = new TextArea("Descripción");
        Select<String> marca = new Select<>();
        marca.setLabel("Marca");
        marca.setItems("CRECONF", "STRIVO");
        marca.setHelperText("STRIVO es la marca propia; CRECONF, los uniformes a pedido.");
        TextField codigo = new TextField("Código (opcional)");
        codigo.setPlaceholder("COM-010, STR-001…");
        Select<String> venta = new Select<>();
        venta.setLabel("Se vende");
        venta.setItems("A pedido", "Por unidad");
        venta.setHelperText("«Por unidad»: prenda STRIVO con stock por talla y color.");
        TextField coleccion = new TextField("Colección STRIVO (opcional)");
        coleccion.setPlaceholder("1ra Exclusiva…");

        FormularioDto<ProductoRequest> binder = new FormularioDto<>(ProductoRequest.class);
        binder.enlazar(nombre, "nombre");
        binder.enlazar(linea, "linea");
        binder.enlazar(precio, "precioBase");
        binder.enlazar(descripcion, "descripcion");
        binder.enlazar(marca, "marca");
        binder.enlazar(codigo, "codigo");
        binder.enlazar(venta, "venta");
        binder.enlazar(coleccion, "coleccion");
        if (existente != null) {
            nombre.setValue(existente.nombre());
            linea.setValue(existente.linea());
            precio.setValue(existente.precioBase());
            descripcion.setValue(existente.descripcion() == null ? "" : existente.descripcion());
            marca.setValue(existente.marca());
            codigo.setValue(existente.codigo() == null ? "" : existente.codigo());
            venta.setValue(existente.venta());
            coleccion.setValue(existente.coleccion() == null ? "" : existente.coleccion());
            tipo.getListDataView().getItems().filter(t -> t.getIdTipoProducto().equals(existente.idTipoProducto()))
                    .findFirst().ifPresent(tipo::setValue);
        } else {
            linea.setValue("Estándar");
            marca.setValue("CRECONF");
            venta.setValue("A pedido");
        }
        // por unidad solo STRIVO; la coleccion es de STRIVO
        Runnable segunMarca = () -> {
            boolean strivo = "STRIVO".equals(marca.getValue());
            coleccion.setVisible(strivo);
            if (!strivo) {
                venta.setValue("A pedido");
            }
            venta.setReadOnly(!strivo);
        };
        marca.addValueChangeListener(e -> segunMarca.run());
        segunMarca.run();

        FormLayout form = new FormLayout(marca, codigo, tipo, nombre, venta, linea, coleccion, precio, descripcion);
        form.setColspan(nombre, 2);
        form.setColspan(descripcion, 2);
        Ui.dialogo(existente == null ? "Nuevo producto" : "Editar producto", form, "Guardar producto", () -> {
            tipo.setInvalid(tipo.getValue() == null);
            if (!binder.valido() || tipo.isInvalid()) {
                throw Ui.incompleto();
            }
            ProductoRequest datos = new ProductoRequest(tipo.getValue().getIdTipoProducto(), nombre.getValue().trim(),
                    linea.getValue(), descripcion.getValue().isBlank() ? null : descripcion.getValue().trim(),
                    precio.getValue(), existente == null ? "BOB" : existente.moneda(), marca.getValue(),
                    codigo.getValue().isBlank() ? null : codigo.getValue().trim(), venta.getValue(),
                    "STRIVO".equals(marca.getValue()) && !coleccion.getValue().isBlank() ? coleccion.getValue().trim() : null);
            ProductoResponse r = existente == null ? productos.crear(datos) : productos.actualizar(existente.idProducto(), datos);
            Ui.exito("Producto «" + r.nombre() + "» guardado");
            alGuardar.accept(r);
        });
    }
}
