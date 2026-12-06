package com.creconf.frontend.views.inventario;

import com.creconf.backend.dto.CompraRequest;
import com.creconf.backend.dto.CompraResponse;
import com.creconf.backend.dto.DetalleCompraRequest;
import com.creconf.backend.dto.InsumoResponse;
import com.creconf.backend.entity.Proveedor;
import com.creconf.backend.service.CompraService;
import com.creconf.backend.service.InsumoService;
import com.creconf.backend.service.ProveedorService;
import com.creconf.frontend.seguridad.UsuarioActual;
import com.creconf.frontend.views.Formatos;
import com.creconf.frontend.views.comunes.*;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.BigDecimalField;
import com.vaadin.flow.component.textfield.TextField;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * CU24 Registrar compra: proveedor, moneda (BOB o USD con tipo de cambio),
 * factura y lineas de insumos. Al guardar, los insumos entran al inventario
 * en la misma operacion (lo hace el backend).
 */
final class NuevaCompraDialogo {

    /** Linea en edicion. */
    static final class Linea {
        final InsumoResponse insumo;
        BigDecimal cantidad;
        BigDecimal costo;

        Linea(InsumoResponse insumo, BigDecimal cantidad, BigDecimal costo) {
            this.insumo = insumo;
            this.cantidad = cantidad;
            this.costo = costo;
        }

        BigDecimal subtotal() {
            return costo == null ? BigDecimal.ZERO : cantidad.multiply(costo);
        }
    }

    private NuevaCompraDialogo() {
    }

    static void abrir(CompraService compras, ProveedorService proveedores, InsumoService insumos,
                      UsuarioActual usuarioActual, List<Linea> sugeridas, Runnable despues) {
        ComboBox<Proveedor> proveedor = Selectores.proveedor(proveedores, "Proveedor");
        proveedor.setRequiredIndicatorVisible(true);
        Select<String> moneda = new Select<>();
        moneda.setLabel("Moneda");
        moneda.setItems("BOB", "USD");
        moneda.setValue("BOB");
        moneda.setItemLabelGenerator(m -> "BOB".equals(m) ? "Bolivianos (BOB)" : "Dólares (USD)");
        BigDecimalField tipoCambio = new BigDecimalField("Tipo de cambio (Bs por 1 USD)");
        tipoCambio.setValue(new BigDecimal("6.96"));
        TextField factura = new TextField("Nº de factura del proveedor");
        moneda.addValueChangeListener(e -> tipoCambio.setVisible("USD".equals(e.getValue())));
        tipoCambio.setVisible(false);

        FormLayout cabecera = new FormLayout(proveedor, factura, moneda, tipoCambio);
        Ui.columnas(cabecera, 2);

        List<Linea> lineas = new ArrayList<>(sugeridas);
        Grid<Linea> grid = new Grid<>();
        Span total = new Span();
        total.addClassName("total-estimado");
        Runnable refrescar = () -> {
            grid.setItems(lineas);
            BigDecimal suma = lineas.stream().map(Linea::subtotal).reduce(BigDecimal.ZERO, BigDecimal::add);
            total.setText("Total: " + suma.setScale(2, java.math.RoundingMode.HALF_UP) + " " + moneda.getValue());
        };
        moneda.addValueChangeListener(e -> refrescar.run());

        grid.addColumn(l -> l.insumo.codigoSku() + " · " + l.insumo.nombre()).setHeader("Insumo").setFlexGrow(2);
        grid.addComponentColumn(l -> campoCantidad(l, null, refrescar)).setHeader("Cantidad").setAutoWidth(true).setFlexGrow(0);
        grid.addComponentColumn(l -> campoCosto(l, null, refrescar)).setHeader("Costo unit.").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(l -> subtotal(l)).setHeader("Subtotal").setAutoWidth(true).setFlexGrow(0);
        Ui.anchoAcciones(grid.addComponentColumn(l -> Ui.acciones(quitar(lineas, l, refrescar))), 1);
        Ui.lista(grid).setAllRowsVisible(true);
        // en el celular cada linea es una tarjeta con sus dos campos editables
        Responsivo.tarjetas(grid, l -> new Tarjeta(l.insumo.codigoSku() + " · " + l.insumo.nombre())
                .extra(Ui.filaCampos(campoCantidad(l, "Cantidad", refrescar), campoCosto(l, "Costo unit.", refrescar)))
                .dato("Subtotal", subtotal(l))
                .botones(quitar(lineas, l, refrescar)));
        grid.setEmptyStateText("Agrega los insumos comprados.");

        ComboBox<InsumoResponse> insumo = Selectores.insumo(insumos, "Insumo");
        insumo.addClassName("campo-largo");
        BigDecimalField cantidad = new BigDecimalField("Cantidad");
        cantidad.addClassName("campo-corto");
        BigDecimalField costo = new BigDecimalField("Costo unitario");
        costo.addClassName("campo-corto");
        Button agregar = Ui.secundario("Agregar", VaadinIcon.PLUS, e -> {
            insumo.setInvalid(insumo.getValue() == null);
            cantidad.setInvalid(cantidad.getValue() == null || cantidad.getValue().signum() <= 0);
            costo.setInvalid(costo.getValue() == null || costo.getValue().signum() < 0);
            if (insumo.isInvalid() || cantidad.isInvalid() || costo.isInvalid()) {
                return;
            }
            lineas.add(new Linea(insumo.getValue(), cantidad.getValue(), costo.getValue()));
            insumo.clear();
            cantidad.clear();
            costo.clear();
            refrescar.run();
        });
        HorizontalLayout nueva = Ui.filaCampos(insumo, cantidad, costo, agregar);
        refrescar.run();

        VerticalLayout contenido = new VerticalLayout(cabecera, nueva, grid, total);
        contenido.setPadding(false);
        Dialog d = Ui.dialogo("Nueva compra", contenido, "Registrar compra", () -> {
            proveedor.setInvalid(proveedor.getValue() == null);
            if (proveedor.isInvalid() || lineas.isEmpty()) {
                if (lineas.isEmpty()) {
                    Ui.aviso("Agrega al menos un insumo.");
                }
                throw Ui.incompleto();
            }
            if (lineas.stream().anyMatch(l -> l.costo == null || l.cantidad.signum() <= 0)) {
                Ui.aviso("Completa la cantidad y el costo de cada línea.");
                throw Ui.incompleto();
            }
            boolean usd = "USD".equals(moneda.getValue());
            CompraResponse c = compras.registrar(new CompraRequest(proveedor.getValue().getIdProveedor(),
                    usuarioActual.idUsuario(), moneda.getValue(), usd ? tipoCambio.getValue() : null,
                    factura.getValue().isBlank() ? null : factura.getValue().trim(),
                    lineas.stream().map(l -> new DetalleCompraRequest(l.insumo.idInsumo(), l.cantidad, l.costo)).toList()));
            Ui.exito("Compra registrada por " + Formatos.bs(c.totalEnBolivianos()) + ": los insumos ya están en el inventario");
            despues.run();
        });
        d.addClassName("dialogo-muy-ancho");
    }

    private static BigDecimalField campoCantidad(Linea l, String etiqueta, Runnable refrescar) {
        BigDecimalField f = new BigDecimalField(etiqueta);
        f.setValue(l.cantidad);
        f.addClassName("campo-corto");
        f.setSuffixComponent(new Span(l.insumo.unidadMedida()));
        f.addValueChangeListener(e -> {
            l.cantidad = e.getValue() == null ? BigDecimal.ZERO : e.getValue();
            refrescar.run();
        });
        return f;
    }

    private static BigDecimalField campoCosto(Linea l, String etiqueta, Runnable refrescar) {
        BigDecimalField f = new BigDecimalField(etiqueta);
        f.setValue(l.costo);
        f.addClassName("campo-corto");
        f.setPlaceholder("0.00");
        f.addValueChangeListener(e -> {
            l.costo = e.getValue();
            refrescar.run();
        });
        return f;
    }

    private static String subtotal(Linea l) {
        return l.subtotal().setScale(2, java.math.RoundingMode.HALF_UP).toPlainString();
    }

    private static List<Accion> quitar(List<Linea> lineas, Linea l, Runnable refrescar) {
        return List.of(Accion.de(VaadinIcon.TRASH, "Quitar", () -> {
            lineas.remove(l);
            refrescar.run();
        }).peligro());
    }
}
