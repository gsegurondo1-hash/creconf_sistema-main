package com.creconf.frontend.views.despacho;

import com.creconf.backend.dto.DespachoResponse;
import com.creconf.backend.service.DespachoService;
import com.creconf.frontend.views.Formatos;
import com.creconf.frontend.views.comunes.Ui;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.AnchorTarget;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.server.StreamResource;

import java.io.ByteArrayInputStream;

/** Fase 3.8: constancia de entrega en PDF (descargar o abrir para imprimir y firmar). */
public final class ConstanciaDialogo {

    private ConstanciaDialogo() {
    }

    public static void abrir(DespachoService despachos, DespachoResponse d) {
        VerticalLayout v = new VerticalLayout(
                Ui.ficha(Ui.dato("Constancia", d.nroConstancia()),
                        Ui.dato("Pedido", d.nroHoja() + " · " + d.nombreCliente()),
                        Ui.dato("Entregado", Formatos.fechaHora(d.fechaEntregado())),
                        Ui.dato("Recibió", d.recibidoPor() == null ? "—"
                                : d.recibidoPor() + (d.documentoRecibe() == null ? "" : " · " + d.documentoRecibe()))),
                Ui.ayuda("Imprímela y hazla firmar a quien recibe; guárdala con la hoja del pedido."),
                enlaces(despachos, d));
        v.setPadding(false);
        Ui.ver("Constancia de entrega · " + d.nroConstancia(), v);
    }

    /** "Descargar constancia (PDF)" y "Abrir para imprimir". */
    public static Component enlaces(DespachoService despachos, DespachoResponse d) {
        StreamResource pdf = new StreamResource("constancia-" + d.nroConstancia() + ".pdf",
                () -> new ByteArrayInputStream(despachos.constanciaPdf(d.idAgenda())));
        pdf.setContentType("application/pdf");
        Anchor descargar = new Anchor(pdf, "Descargar constancia (PDF)");
        descargar.getElement().setAttribute("download", true);
        descargar.addClassName("boton-enlace");
        Anchor imprimir = new Anchor(pdf, "Abrir para imprimir");
        imprimir.setTarget(AnchorTarget.BLANK);
        imprimir.addClassName("boton-enlace");
        Div enlaces = new Div(descargar, imprimir);
        enlaces.addClassName("acciones-documento");
        return enlaces;
    }
}
