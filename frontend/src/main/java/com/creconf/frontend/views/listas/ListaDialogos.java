package com.creconf.frontend.views.listas;

import com.creconf.backend.dto.Listas;
import com.creconf.backend.service.ListaConfirmadaService;
import com.creconf.frontend.views.Formatos;
import com.creconf.frontend.views.comunes.Ui;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H4;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;

import java.util.List;

/** Ver una lista confirmada (la vigente o una version anterior) con su PDF y su historial. */
public final class ListaDialogos {

    private ListaDialogos() {
    }

    /** version null = la vigente. */
    public static void ver(ListaConfirmadaService listas, Integer idPedido, Integer version) {
        Listas.Lista l = version == null
                ? listas.vigente(idPedido).orElseThrow(() -> new IllegalStateException("Sin lista"))
                : listas.version(idPedido, version);
        VerticalLayout contenido = new VerticalLayout(ListaTabla.ficha(l), ListaTabla.enlaces(listas, l), ListaTabla.tablas(l),
                historial(listas, idPedido, l.version()));
        contenido.setPadding(false);
        Ui.ver("Lista " + (version == null ? "vigente" : "v" + l.version()) + " · " + l.nroHoja(), contenido)
                .addClassName("dialogo-muy-ancho");
    }

    /** Contenido para la pestaña "Lista" del detalle del pedido (sin dialogo). */
    public static Component pestana(ListaConfirmadaService listas, Listas.Lista l) {
        VerticalLayout v = new VerticalLayout(ListaTabla.ficha(l), ListaTabla.enlaces(listas, l), ListaTabla.tablas(l),
                historial(listas, l.idPedido(), l.version()));
        v.setPadding(false);
        return v;
    }

    private static Component historial(ListaConfirmadaService listas, Integer idPedido, int mostrando) {
        List<Listas.Version> versiones = listas.versiones(idPedido);
        Div cont = new Div();
        cont.addClassName("lista-historial");
        if (versiones.size() <= 1) {
            return cont;
        }
        cont.add(new H4("Historial de versiones"));
        for (Listas.Version v : versiones) {
            Span texto = new Span("v" + v.version() + " · " + Formatos.fechaHora(v.fecha()) + " · " + v.coordinador()
                    + " · " + v.totalUnidades() + " prendas" + (v.motivoCambio() == null ? "" : " · «" + v.motivoCambio() + "»"));
            Div fila = new Div(texto);
            fila.addClassName("lista-version");
            if (v.version() == mostrando) {
                fila.add(Ui.etiqueta("Mostrando", Ui.Tono.INFO));
            } else {
                Button abrir = new Button("Ver v" + v.version(), e -> ver(listas, idPedido, v.version()));
                abrir.addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE);
                fila.add(abrir);
            }
            cont.add(fila);
        }
        return cont;
    }
}
