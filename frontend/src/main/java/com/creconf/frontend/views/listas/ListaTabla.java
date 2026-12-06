package com.creconf.frontend.views.listas;

import com.creconf.backend.dto.Archivos;
import com.creconf.backend.dto.Listas;
import com.creconf.backend.entity.MoldeLista;
import com.creconf.backend.service.ListaConfirmadaService;
import com.creconf.frontend.views.Formatos;
import com.creconf.frontend.views.comunes.Ui;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.AnchorTarget;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H4;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.dom.Element;
import com.vaadin.flow.server.StreamResource;

import java.io.ByteArrayInputStream;
import java.util.List;

/**
 * Muestra una version de la lista confirmada (solo lectura): una tabla por molde con las tallas
 * en filas y los tipos de prenda en columnas, sus totales y observaciones. Tambien arma los
 * enlaces de la hoja de trabajo en PDF y del Excel de respaldo.
 */
public final class ListaTabla {

    private ListaTabla() {
    }

    /** Tablas por molde (solo los moldes con prendas) y el total general. */
    public static Component tablas(Listas.Lista l) {
        Div cont = new Div();
        cont.addClassName("lista-tablas");
        List<Listas.TipoPrenda> tipos = l.tipos().stream()
                .filter(t -> l.celdas().stream().anyMatch(c -> c.idTipoPrenda().equals(t.idTipoPrenda())))
                .toList();
        for (MoldeLista m : MoldeLista.values()) {
            if (l.totalMolde(m) == 0) {
                continue;
            }
            H4 titulo = new H4(m.getValorBd() + " · " + l.totalMolde(m));
            titulo.addClassName("lista-molde-titulo");
            Element tabla = new Element("table");
            tabla.getClassList().add("tabla-tallas");
            Element cab = new Element("tr");
            cab.appendChild(th("Talla"));
            tipos.forEach(t -> cab.appendChild(th(t.nombre())));
            cab.appendChild(th("Total"));
            cab.appendChild(th("Observación"));
            tabla.appendChild(new Element("thead").appendChild(cab));
            Element cuerpo = new Element("tbody");
            for (String talla : l.tallasDe(m)) {
                int total = tipos.stream().mapToInt(t -> l.cantidad(m, talla, t.idTipoPrenda())).sum();
                String obs = l.observacion(m, talla);
                if (total == 0 && obs == null) {
                    continue;
                }
                Element tr = new Element("tr");
                tr.appendChild(td(talla, "talla"));
                for (Listas.TipoPrenda t : tipos) {
                    int n = l.cantidad(m, talla, t.idTipoPrenda());
                    tr.appendChild(td(n == 0 ? "" : String.valueOf(n), "numero"));
                }
                tr.appendChild(td(String.valueOf(total), "numero total"));
                tr.appendChild(td(obs == null ? "" : obs, "obs"));
                cuerpo.appendChild(tr);
            }
            Element pie = new Element("tr");
            pie.getClassList().add("fila-total");
            pie.appendChild(td("Total", "talla"));
            for (Listas.TipoPrenda t : tipos) {
                int n = l.tallasDe(m).stream().mapToInt(ta -> l.cantidad(m, ta, t.idTipoPrenda())).sum();
                pie.appendChild(td(n == 0 ? "" : String.valueOf(n), "numero"));
            }
            pie.appendChild(td(String.valueOf(l.totalMolde(m)), "numero total"));
            pie.appendChild(td("", "obs"));
            cuerpo.appendChild(pie);
            tabla.appendChild(cuerpo);
            Div desplazable = new Div();
            desplazable.addClassName("tabla-tallas-marco");
            desplazable.getElement().appendChild(tabla);
            cont.add(titulo, desplazable);
        }
        StringBuilder porTipo = new StringBuilder();
        for (Listas.TipoPrenda t : tipos) {
            int n = l.celdas().stream().filter(c -> c.idTipoPrenda().equals(t.idTipoPrenda())).mapToInt(Listas.Celda::cantidad).sum();
            porTipo.append(porTipo.isEmpty() ? "" : " · ").append(t.nombre()).append(": ").append(n);
        }
        Span total = new Span("Total general: " + l.totalUnidades() + " prendas");
        total.addClassName("total-estimado");
        Span detalle = new Span(porTipo.toString());
        detalle.addClassName("texto-ayuda");
        cont.add(total, detalle);
        return cont;
    }

    /** Datos de la version (quien, cuando, tela, modelo, observacion general y motivo del cambio). */
    public static Component ficha(Listas.Lista l) {
        List<Component> datos = new java.util.ArrayList<>(List.of(
                Ui.dato("Hoja de trabajo", l.nroHojaTrabajo()),
                Ui.dato("Versión", "v" + l.version()),
                Ui.dato("Confirmó", l.coordinador() + " · " + Formatos.fechaHora(l.fecha())),
                Ui.dato("Tela", l.tela() == null ? "—" : l.tela()),
                Ui.dato("Modelo", l.modelo() == null ? "—" : l.modelo()),
                Ui.dato("Observación general", l.observacionGeneral() == null ? "—" : l.observacionGeneral())));
        if (l.motivoCambio() != null) {
            datos.add(Ui.dato("Qué se corrigió", l.motivoCambio()));
        }
        return Ui.ficha(datos.toArray(Component[]::new));
    }

    /** "Descargar PDF", "Abrir para imprimir" y, si hay, el Excel de respaldo. */
    public static Component enlaces(ListaConfirmadaService listas, Listas.Lista l) {
        String nombre = (l.nroHojaTrabajo() == null ? l.nroHoja() : l.nroHojaTrabajo()) + (l.version() > 1 ? "-v" + l.version() : "") + ".pdf";
        StreamResource pdf = new StreamResource(nombre,
                () -> new ByteArrayInputStream(listas.hojaDeTrabajoPdf(l.idPedido(), l.version())));
        pdf.setContentType("application/pdf");
        Anchor descargar = new Anchor(pdf, "Descargar hoja de trabajo (PDF)");
        descargar.getElement().setAttribute("download", true);
        descargar.addClassName("boton-enlace");
        Anchor imprimir = new Anchor(pdf, "Abrir para imprimir");
        imprimir.setTarget(AnchorTarget.BLANK);
        imprimir.addClassName("boton-enlace");
        Div enlaces = new Div(descargar, imprimir);
        enlaces.addClassName("acciones-documento");
        if (l.idArchivoRespaldo() != null) {
            StreamResource excel = new StreamResource(l.nombreRespaldo() == null ? "lista-personalizacion" : l.nombreRespaldo(), () -> {
                Archivos.Contenido c = listas.respaldo(l.idLista());
                return new ByteArrayInputStream(c.datos());
            });
            Anchor respaldo = new Anchor(excel, "Excel de personalización");
            respaldo.getElement().setAttribute("download", true);
            respaldo.addClassName("boton-enlace");
            enlaces.add(respaldo);
        }
        return enlaces;
    }

    private static Element th(String texto) {
        Element th = new Element("th");
        th.setText(texto);
        return th;
    }

    private static Element td(String texto, String clase) {
        Element td = new Element("td");
        td.setText(texto);
        for (String c : clase.split(" ")) {
            td.getClassList().add(c);
        }
        return td;
    }
}
