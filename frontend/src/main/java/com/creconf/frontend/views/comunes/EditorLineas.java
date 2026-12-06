package com.creconf.frontend.views.comunes;

import com.creconf.backend.dto.DetallePedidoItemRequest;
import com.creconf.backend.dto.DetallePedidoRequest;
import com.creconf.backend.dto.ProductoResponse;
import com.creconf.backend.entity.VarianteProducto;
import com.creconf.backend.service.ProductoService;
import com.creconf.backend.service.VarianteProductoService;
import com.creconf.frontend.views.Formatos;
import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.Scroller;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.BigDecimalField;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.TextField;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Lineas de un pedido o de una proforma: producto -> talla/color ->
 * cantidad -> precio (opcional: si se deja vacio se cobra el de catalogo).
 * Con personalizacion, cada linea puede llevar dorsal y nombre por prenda.
 * El total que se muestra es un ESTIMADO; el definitivo lo calcula el backend.
 */
public class EditorLineas extends Composite<VerticalLayout> {

    /** Una linea en edicion. */
    public static final class Linea {
        final ProductoResponse producto;
        final VarianteProducto variante;
        int cantidad;
        BigDecimal precio;             // null = precio de catalogo
        List<DetallePedidoItemRequest> items = new ArrayList<>();

        Linea(ProductoResponse producto, VarianteProducto variante, int cantidad, BigDecimal precio) {
            this.producto = producto;
            this.variante = variante;
            this.cantidad = cantidad;
            this.precio = precio;
        }

        BigDecimal precioCatalogo() {
            return producto.precioBase().add(variante.getSobreprecio());
        }

        BigDecimal precioEfectivo() {
            return precio != null ? precio : precioCatalogo();
        }

        BigDecimal subtotal() {
            return precioEfectivo().multiply(BigDecimal.valueOf(cantidad));
        }
    }

    private final boolean conPersonalizacion;
    private final List<Linea> lineas = new ArrayList<>();
    private final Grid<Linea> grid = new Grid<>();
    private final Span total = new Span();
    private Runnable alCambiar = () -> { };
    private ComboBox<ProductoResponse> selectorProducto;
    private List<ProductoResponse> todosLosProductos = List.of();

    public EditorLineas(ProductoService productos, VarianteProductoService variantes, boolean conPersonalizacion) {
        this.conPersonalizacion = conPersonalizacion;

        ComboBox<ProductoResponse> producto = Selectores.producto(productos, "Producto");
        producto.addClassName("campo-largo");
        selectorProducto = producto;
        todosLosProductos = producto.getListDataView().getItems().toList();
        ComboBox<VarianteProducto> variante = new ComboBox<>("Talla / color");
        variante.setItemLabelGenerator(v -> v.getTalla() + " · " + v.getColorBase() + ajusteTexto(v.getSobreprecio(), " (", ")"));
        variante.addClassName("campo-medio");
        variante.setEnabled(false);
        IntegerField cantidad = new IntegerField("Cantidad");
        cantidad.setMin(1);
        cantidad.setValue(1);
        cantidad.setStepButtonsVisible(true);
        cantidad.addClassName("campo-corto");
        BigDecimalField precio = new BigDecimalField("Precio unitario (opcional)");
        precio.setPlaceholder("De catálogo");
        precio.addClassName("campo-medio");

        producto.addValueChangeListener(e -> {
            variante.clear();
            variante.setEnabled(e.getValue() != null);
            variante.setItems(e.getValue() == null ? List.of()
                    : variantes.listarPorProducto(e.getValue().idProducto()).stream()
                    .filter(v -> Boolean.TRUE.equals(v.getHabilitado())).toList());
        });
        variante.addValueChangeListener(e -> precio.setHelperText(e.getValue() == null || producto.getValue() == null ? null
                : "Catálogo: " + Formatos.bs(producto.getValue().precioBase().add(e.getValue().getSobreprecio()))));

        Button agregar = Ui.secundario("Agregar línea", VaadinIcon.PLUS, e -> {
            boolean ok = true;
            producto.setInvalid(producto.getValue() == null);
            variante.setInvalid(variante.getValue() == null);
            cantidad.setInvalid(cantidad.getValue() == null || cantidad.getValue() < 1);
            if (producto.isInvalid() || variante.isInvalid() || cantidad.isInvalid()) {
                ok = false;
            }
            if (precio.getValue() != null && precio.getValue().signum() < 0) {
                precio.setInvalid(true);
                ok = false;
            }
            if (!ok) {
                return;
            }
            agregar(producto.getValue(), variante.getValue(), cantidad.getValue(), precio.getValue());
            variante.clear();
            cantidad.setValue(1);
            precio.clear();
        });

        HorizontalLayout nueva = Ui.filaCampos(producto, variante, cantidad, precio, agregar);

        grid.addColumn(l -> l.producto.nombre()).setHeader("Producto").setFlexGrow(2);
        grid.addColumn(l -> l.variante.getTalla() + " · " + l.variante.getColorBase()).setHeader("Talla / color").setFlexGrow(1);
        grid.addColumn(l -> l.cantidad).setHeader("Cant.").setAutoWidth(true).setFlexGrow(0);
        var ajuste = grid.addColumn(l -> l.variante.getSobreprecio().signum() == 0 ? "—" : ajusteTexto(l.variante.getSobreprecio(), "", ""))
                .setHeader("Ajuste talla").setAutoWidth(true).setFlexGrow(0);
        Responsivo.soloPc(ajuste);
        grid.addColumn(l -> Formatos.bs(l.precioEfectivo()) + (l.precio == null ? " (catálogo)" : ""))
                .setHeader("Precio unit.").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(l -> Formatos.bs(l.subtotal())).setHeader("Subtotal").setAutoWidth(true).setFlexGrow(0);
        if (conPersonalizacion) {
            grid.addComponentColumn(l -> Ui.botones(List.of(personalizacion(l)), ButtonVariant.LUMO_SMALL))
                    .setHeader("Dorsales / nombres").setAutoWidth(true).setFlexGrow(0);
        }
        Ui.anchoAcciones(grid.addComponentColumn(l -> Ui.acciones(List.of(quitar(l)))), 1);
        Ui.lista(grid);
        // en el celular: una tarjeta por linea, con "Personalizar" y "Quitar" como botones
        Responsivo.tarjetas(grid, l -> new Tarjeta(l.producto.nombre())
                .subtitulo(l.variante.getTalla() + " · " + l.variante.getColorBase())
                .dato("Cantidad", String.valueOf(l.cantidad))
                .dato("Ajuste talla", l.variante.getSobreprecio().signum() == 0 ? null : ajusteTexto(l.variante.getSobreprecio(), "", ""))
                .dato("Precio unit.", Formatos.bs(l.precioEfectivo()) + (l.precio == null ? " (catálogo)" : ""))
                .dato("Subtotal", Formatos.bs(l.subtotal()))
                .botones(conPersonalizacion ? List.of(personalizacion(l), quitar(l)) : List.of(quitar(l))));
        grid.setEmptyStateText("Agrega al menos una línea.");
        grid.setAllRowsVisible(true);

        total.addClassName("total-estimado");
        getContent().setPadding(false);
        getContent().add(nueva, grid, total);
        refrescar();
    }

    /** "+Bs 20,00" o "−Bs 20,00": ajuste fijo de la talla sobre el precio base (V19). */
    static String ajusteTexto(BigDecimal ajuste, String antes, String despues) {
        if (ajuste == null || ajuste.signum() == 0) {
            return "";
        }
        return antes + (ajuste.signum() > 0 ? "+" : "−") + Formatos.bs(ajuste.abs()) + despues;
    }

    /**
     * Proforma STRIVO: el selector ofrece solo prendas STRIVO por unidad (y quita las lineas que no lo
     * son). false vuelve a ofrecer todo el portafolio (venta cruzada).
     */
    public void soloStrivoPorUnidad(boolean solo) {
        selectorProducto.setItems(solo ? todosLosProductos.stream()
                .filter(p -> "STRIVO".equals(p.marca()) && "Por unidad".equals(p.venta())).toList() : todosLosProductos);
        if (solo && lineas.removeIf(l -> !("STRIVO".equals(l.producto.marca()) && "Por unidad".equals(l.producto.venta())))) {
            refrescar();
        }
    }

    private void agregar(ProductoResponse producto, VarianteProducto variante, int cantidad, BigDecimal precio) {
        // El backend no admite la misma variante en dos lineas: se suman.
        for (Linea l : lineas) {
            if (l.variante.getIdVariante().equals(variante.getIdVariante())) {
                l.cantidad += cantidad;
                if (precio != null) {
                    l.precio = precio;
                }
                refrescar();
                Ui.aviso("Esa talla/color ya estaba: se sumó la cantidad.");
                return;
            }
        }
        lineas.add(new Linea(producto, variante, cantidad, precio));
        refrescar();
    }

    private Accion personalizacion(Linea l) {
        return Accion.de(VaadinIcon.USER_CARD, l.items.isEmpty() ? "Personalizar" : l.items.size() + " de " + l.cantidad,
                () -> personalizar(l));
    }

    private Accion quitar(Linea l) {
        return Accion.de(VaadinIcon.TRASH, "Quitar línea", () -> {
            lineas.remove(l);
            refrescar();
        }).peligro();
    }

    private void personalizar(Linea linea) {
        VerticalLayout filas = new VerticalLayout();
        filas.setPadding(false);
        filas.setSpacing(false);
        List<IntegerField> dorsales = new ArrayList<>();
        List<TextField> nombres = new ArrayList<>();
        List<TextField> notas = new ArrayList<>();
        for (int i = 0; i < linea.cantidad; i++) {
            DetallePedidoItemRequest actual = i < linea.items.size() ? linea.items.get(i) : null;
            IntegerField dorsal = new IntegerField();
            dorsal.setPlaceholder("Dorsal");
            dorsal.setMin(0);
            dorsal.addClassName("campo-corto");
            TextField nombre = new TextField();
            nombre.setPlaceholder("Nombre en la prenda");
            nombre.setMaxLength(100);
            nombre.addClassName("campo-largo");
            TextField nota = new TextField();
            nota.setPlaceholder("Observación");
            nota.addClassName("campo-medio");
            if (actual != null) {
                dorsal.setValue(actual.numeroDorsal());
                nombre.setValue(actual.nombrePersonalizado() == null ? "" : actual.nombrePersonalizado());
                nota.setValue(actual.observacion() == null ? "" : actual.observacion());
            }
            dorsales.add(dorsal);
            nombres.add(nombre);
            notas.add(nota);
            Span n = new Span("Prenda " + (i + 1));
            n.addClassName("numero-prenda");
            HorizontalLayout fila = Ui.filaCampos(n, dorsal, nombre, nota);
            fila.setAlignItems(FlexComponent.Alignment.CENTER);
            fila.addClassName("fila-prenda");
            filas.add(fila);
        }
        Scroller scroller = new Scroller(filas);
        scroller.addClassName("lista-con-scroll");
        Dialog d = Ui.dialogo("Personalización · " + linea.producto.nombre() + " " + linea.variante.getTalla(),
                new VerticalLayout(Ui.ayuda("Deja vacías las prendas sin personalizar."), scroller), "Listo", () -> {
                    List<DetallePedidoItemRequest> items = new ArrayList<>();
                    for (int i = 0; i < linea.cantidad; i++) {
                        Integer dorsal = dorsales.get(i).getValue();
                        String nombre = nombres.get(i).getValue().trim();
                        String nota = notas.get(i).getValue().trim();
                        if (dorsal != null || !nombre.isEmpty() || !nota.isEmpty()) {
                            items.add(new DetallePedidoItemRequest(dorsal, nombre.isEmpty() ? null : nombre,
                                    nota.isEmpty() ? null : nota));
                        }
                    }
                    linea.items = items;
                    refrescar();
                });
        d.addClassName("dialogo-ancho");
    }

    private void refrescar() {
        grid.setItems(lineas);
        BigDecimal suma = lineas.stream().map(Linea::subtotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        int prendas = lineas.stream().mapToInt(l -> l.cantidad).sum();
        total.setText(lineas.isEmpty() ? "" : "Total estimado: " + Formatos.bs(suma) + " · " + prendas + " prendas");
        alCambiar.run();
    }

    public void alCambiar(Runnable accion) {
        this.alCambiar = accion;
    }

    public boolean estaVacio() {
        return lineas.isEmpty();
    }

    /** Lineas listas para el servicio (PedidoRequest / CotizacionRequest). */
    public List<DetallePedidoRequest> lineas() {
        return lineas.stream()
                .map(l -> new DetallePedidoRequest(l.variante.getIdVariante(), l.cantidad, l.precio,
                        conPersonalizacion && !l.items.isEmpty() ? List.copyOf(l.items) : null))
                .toList();
    }
}
