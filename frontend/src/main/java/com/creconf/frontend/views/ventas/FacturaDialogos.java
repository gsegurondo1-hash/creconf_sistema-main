package com.creconf.frontend.views.ventas;

import com.creconf.backend.dto.EmitirFacturaRequest;
import com.creconf.backend.dto.FacturaResponse;
import com.creconf.backend.dto.PedidoResumenResponse;
import com.creconf.backend.service.FacturaService;
import com.creconf.frontend.views.Formatos;
import com.creconf.frontend.views.comunes.FormularioDto;
import com.creconf.frontend.views.comunes.Ui;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;

import java.util.List;

/** CU17 Emitir y anular facturas (desde Facturas o desde el detalle del pedido). */
public final class FacturaDialogos {

    private FacturaDialogos() {
    }

    /**
     * Emite la factura de un pedido. candidatos: pedidos para elegir (si pedido
     * es null). La regla "pagado en su totalidad" la valida el backend.
     */
    public static void emitir(FacturaService facturas, PedidoResumenResponse pedido,
                              List<PedidoResumenResponse> candidatos, Runnable despues) {
        ComboBox<PedidoResumenResponse> elegido = new ComboBox<>("Pedido");
        elegido.setItems(candidatos);
        elegido.setItemLabelGenerator(p -> p.nroHoja() + " · " + p.nombreCliente() + " · " + Formatos.bs(p.totalPedido()));
        elegido.setRequiredIndicatorVisible(true);
        elegido.setHelperText("Se factura un pedido pagado en su totalidad, por su total.");
        TextField nit = new TextField("NIT / CI");
        TextField razon = new TextField("Razón social");
        TextArea descripcion = new TextArea("Descripción de lo facturado");
        descripcion.setMaxLength(500);
        descripcion.setPlaceholder("Ej.: 25 conjuntos deportivos sublimados, tallas S a XL");
        descripcion.setHelperText("Se imprime en la factura. Si la dejas vacía: «Confección de uniformes deportivos según pedido …».");
        elegido.addValueChangeListener(e -> {
            if (e.getValue() != null && razon.isEmpty()) {
                razon.setValue(e.getValue().nombreCliente());
            }
        });
        if (pedido != null) {
            elegido.setItems(List.of(pedido));
            elegido.setValue(pedido);
            elegido.setReadOnly(true);
        }

        FormularioDto<EmitirFacturaRequest> binder = new FormularioDto<>(EmitirFacturaRequest.class);
        binder.enlazar(nit, "nitCi");
        binder.enlazar(razon, "razonSocial");
        binder.enlazar(descripcion, "descripcion");

        FormLayout form = new FormLayout(elegido, nit, razon, descripcion);
        form.setColspan(descripcion, 2);
        form.setColspan(elegido, 2);
        Ui.dialogo("Emitir factura", new VerticalLayout(form,
                Ui.ayuda("El CUF es simulado: la facturación electrónica real requiere integración con el SIN.")),
                "Emitir factura", () -> {
                    elegido.setInvalid(elegido.getValue() == null);
                    if (!binder.valido() || elegido.isInvalid()) {
                        throw Ui.incompleto();
                    }
                    FacturaResponse f = facturas.emitir(new EmitirFacturaRequest(elegido.getValue().idPedido(),
                            nit.getValue().trim(), razon.getValue().trim(),
                            descripcion.getValue().isBlank() ? null : descripcion.getValue().trim()));
                    Ui.exito("Factura " + f.nroFactura() + " emitida por " + Formatos.bs(f.montoTotal()));
                    despues.run();
                });
    }

    /**
     * La factura como se imprime: datos del comprador, descripcion de lo facturado y total.
     * "Imprimir" usa la impresion del navegador; styles.css deja solo la factura en el papel.
     */
    public static void ver(FacturaResponse f) {
        com.vaadin.flow.component.html.H2 titulo = new com.vaadin.flow.component.html.H2("FACTURA " + f.nroFactura());
        com.vaadin.flow.component.html.Div encabezado = new com.vaadin.flow.component.html.Div(
                new com.vaadin.flow.component.html.Span("CRECONF · Santa Cruz, Bolivia"), titulo);
        encabezado.addClassName("factura-encabezado");

        com.vaadin.flow.component.html.Div datos = Ui.ficha(
                Ui.dato("Fecha de emisión", Formatos.fechaHora(f.fechaEmision())),
                Ui.dato("NIT/CI - Razón social", f.nitRazonSocial()),
                Ui.dato("Pedido", f.nroHoja()),
                Ui.dato("Estado", com.creconf.frontend.views.comunes.Estados.factura(f.estado())));

        com.vaadin.flow.component.html.Div detalle = new com.vaadin.flow.component.html.Div(
                Ui.dato("Descripción", f.descripcion() == null ? "—" : f.descripcion()),
                Ui.dato("Total", Formatos.bs(f.montoTotal())));
        detalle.addClassName("factura-detalle");

        com.vaadin.flow.component.html.Div pie = new com.vaadin.flow.component.html.Div(
                new com.vaadin.flow.component.html.Span("CUF: " + f.cuf()),
                Ui.ayuda("CUF simulado: la facturación electrónica real requiere integración con el SIN."));
        pie.addClassName("factura-pie");

        com.vaadin.flow.component.html.Div hoja = new com.vaadin.flow.component.html.Div(encabezado, datos, detalle, pie);
        hoja.addClassName("factura-imprimible");
        if (f.estado() == com.creconf.backend.entity.EstadoFactura.ANULADA) {
            hoja.add(Ui.caja("ANULADA: " + f.motivoAnulacion(), Ui.Tono.ERROR));
        }

        var dialogo = Ui.ver("Factura " + f.nroFactura(), hoja);
        dialogo.addClassName("dialogo-ancho");
        dialogo.addClassName("dialogo-factura");
        com.vaadin.flow.component.button.Button imprimir = Ui.primario("Imprimir", com.vaadin.flow.component.icon.VaadinIcon.PRINT,
                e -> e.getSource().getUI().ifPresent(ui -> ui.getPage().executeJs("window.print()")));
        dialogo.getFooter().add(imprimir);
    }

    /** Anula con motivo obligatorio y confirmacion (no se puede deshacer; luego se puede emitir otra). */
    public static void anular(FacturaService facturas, FacturaResponse f, Runnable despues) {
        TextArea motivo = new TextArea("Motivo de la anulación");
        motivo.setWidthFull();
        motivo.setRequiredIndicatorVisible(true);
        Ui.dialogo("Anular factura " + f.nroFactura(), new VerticalLayout(
                Ui.ayuda("La factura queda «Anulada» y no se puede revertir. Después puedes emitir otra para el mismo pedido."),
                motivo), "Anular factura", () -> {
            if (motivo.getValue().isBlank()) {
                motivo.setInvalid(true);
                throw Ui.incompleto();
            }
            facturas.anular(f.idFactura(), motivo.getValue().trim());
            Ui.exito("Factura " + f.nroFactura() + " anulada");
            despues.run();
        });
    }
}
