package com.creconf.frontend.views.ventas;

import com.creconf.backend.dto.PagoRequest;
import com.creconf.backend.dto.PagoResponse;
import com.creconf.backend.dto.PedidoResponse;
import com.creconf.backend.entity.TipoPago;
import com.creconf.backend.service.PagoService;
import com.creconf.frontend.views.Formatos;
import com.creconf.frontend.views.comunes.CampoImagen;
import com.creconf.frontend.views.comunes.FormularioDto;
import com.creconf.frontend.views.comunes.Ui;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.BigDecimalField;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.icon.VaadinIcon;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.function.Consumer;

/**
 * CU16 Registrar pago (Fase 3.2): efectivo (entra verificado) o QR (queda pendiente hasta
 * revisar el comprobante). Tipo de pago entre los 6 de la empresa (se propone solo al escribir
 * el monto), % del total, detalle y comprobante como imagen (subir, arrastrar o Ctrl+V).
 */
final class PagoDialogo {

    /** Tamaño maximo que se avisa en la pantalla (el que vale es creconf.archivos.max-mb-imagen). */
    private static final int MAX_MB = 10; // creconf.archivos.max-mb-imagen: luego se comprime

    private PagoDialogo() {
    }

    static void abrir(PagoService pagos, Integer idUsuario, PedidoResponse pedido, Consumer<PagoResponse> alGuardar) {
        boolean prospecto = pedido.esProspecto();
        BigDecimalField monto = new BigDecimalField("Monto (Bs)");
        if (prospecto) {
            // V28: aun no hay total; todo pago es anticipo de diseño y cuenta para el 50% al confirmar
            monto.setHelperText("Anticipo de diseño: cuenta para el 50% cuando se confirme el pedido.");
        } else {
            monto.setValue(pedido.saldoPendiente());
            monto.setHelperText("Saldo pendiente: " + Formatos.bs(pedido.saldoPendiente()));
        }
        Select<String> metodo = new Select<>();
        metodo.setLabel("Método de pago");
        metodo.setItems("Efectivo", "QR");
        metodo.setValue("Efectivo");
        Select<TipoPago> tipo = new Select<>();
        tipo.setLabel("Tipo de pago");
        tipo.setItems(TipoPago.values());
        tipo.setItemLabelGenerator(TipoPago::getValorBd);
        Span porcentaje = new Span();
        porcentaje.addClassName("texto-ayuda");
        TextField nroQr = new TextField("Nº de comprobante QR");
        TextArea detalle = new TextArea("Detalle del pago (opcional)");
        detalle.setMaxLength(500);
        detalle.setPlaceholder("Ej.: pagó la tesorera del club; falta el recibo firmado…");
        CampoImagen comprobante = new CampoImagen("Comprobante (imagen)", MAX_MB);

        FormularioDto<PagoRequest> binder = new FormularioDto<>(PagoRequest.class);
        binder.enlazar(monto, "montoPagado");
        binder.enlazar(metodo, "metodoPago");
        binder.enlazar(tipo, "tipoPago");
        binder.enlazar(nroQr, "nroComprobanteQr");
        binder.enlazar(detalle, "detalle");

        // al escribir el monto: tipo que corresponde y % del total
        Runnable segunMonto = () -> {
            BigDecimal m = monto.getValue();
            if (prospecto) {
                tipo.setValue(TipoPago.ANTICIPO_DISENO);
                tipo.setReadOnly(true);
                return;
            }
            if (m == null || m.signum() <= 0 || pedido.totalPedido().signum() == 0) {
                porcentaje.setText("");
                return;
            }
            tipo.setValue(pagos.tipoSugerido(pedido.idPedido(), m));
            BigDecimal pct = m.multiply(BigDecimal.valueOf(100)).divide(pedido.totalPedido(), 2, RoundingMode.HALF_UP);
            porcentaje.setText("Es el " + Formatos.porcentaje(pct) + " del total del pedido ("
                    + Formatos.bs(pedido.totalPedido()) + ").");
        };
        monto.addValueChangeListener(e -> segunMonto.run());
        segunMonto.run();

        Runnable segunMetodo = () -> nroQr.setVisible("QR".equals(metodo.getValue()));
        metodo.addValueChangeListener(e -> segunMetodo.run());
        segunMetodo.run();

        FormLayout form = new FormLayout(monto, metodo, tipo, nroQr, porcentaje, detalle, comprobante);
        Ui.columnas(form, 2);
        form.setColspan(porcentaje, 2);
        form.setColspan(detalle, 2);
        form.setColspan(comprobante, 2);

        Ui.dialogo("Registrar pago · " + pedido.nroHoja(),
                new VerticalLayout(
                        Ui.ayuda("El efectivo cuenta de inmediato. Un pago QR queda «Pendiente» hasta que se "
                                + "verifique el comprobante; recién entonces baja el saldo."), form),
                "Registrar pago", () -> {
                    if (!binder.valido()) {
                        throw Ui.incompleto();
                    }
                    boolean qr = "QR".equals(metodo.getValue());
                    PagoResponse p = pagos.registrar(new PagoRequest(pedido.idPedido(), monto.getValue(),
                                    metodo.getValue(), tipo.getValue(),
                                    qr && !nroQr.getValue().isBlank() ? nroQr.getValue().trim() : null,
                                    detalle.getValue().isBlank() ? null : detalle.getValue().trim()),
                            comprobante.getValor(), idUsuario);
                    Ui.exito(qr ? "Pago QR registrado: queda pendiente de verificación"
                            : "Pago registrado. Saldo: " + Formatos.bs(p.saldoPendientePedido()));
                    alGuardar.accept(p);
                }).addClassName("dialogo-ancho");
    }

    /** Comprobante de un pago en las listas: la imagen (si hay), el link de pagos viejos o el nº de QR. */
    static Component comprobante(PagoService pagos, PagoResponse p) {
        if (p.tieneComprobante()) {
            Button ver = new Button(p.nroComprobanteQr() == null ? "Ver imagen" : p.nroComprobanteQr(),
                    VaadinIcon.PICTURE.create(),
                    e -> com.creconf.frontend.views.comunes.VisorImagen.abrir(
                            "Comprobante · " + p.nroHoja() + " · " + Formatos.bs(p.montoPagado()), pagos.comprobante(p.idPago())));
            ver.addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE);
            return ver;
        }
        if (p.comprobanteUrl() != null) {
            return new Anchor(p.comprobanteUrl(), p.nroComprobanteQr() == null ? "Ver comprobante" : p.nroComprobanteQr(),
                    com.vaadin.flow.component.html.AnchorTarget.BLANK);
        }
        return new Span(p.nroComprobanteQr() == null ? "—" : p.nroComprobanteQr());
    }
}
