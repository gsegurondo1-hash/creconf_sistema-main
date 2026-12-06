package com.creconf.frontend.views.comunes;

import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.function.Function;

/**
 * Graficos de barras dibujados con Div/CSS (sin Vaadin Charts, que es
 * comercial). La altura/ancho de cada barra es proporcional al maximo; al
 * pasar el mouse se ve el valor exacto.
 */
public final class Barras {

    /** Una serie de valores (una barra por categoria), con su color (clase CSS serie-1, serie-2...). */
    public record Serie(String nombre, List<BigDecimal> valores, int color) {
    }

    /** Una fila de barra horizontal. */
    public record Fila(String etiqueta, BigDecimal valor, Ui.Tono tono) {
    }

    private Barras() {
    }

    /**
     * Barras verticales agrupadas: por cada etiqueta (p. ej. mes) una barra por serie
     * (p. ej. vendido y cobrado).
     */
    public static Div agrupadas(List<String> etiquetas, List<Serie> series, Function<BigDecimal, String> formato) {
        BigDecimal max = series.stream().flatMap(s -> s.valores().stream())
                .filter(v -> v != null).max(BigDecimal::compareTo).orElse(BigDecimal.ZERO);

        Div grafico = new Div();
        grafico.addClassName("grafico-columnas");
        for (int i = 0; i < etiquetas.size(); i++) {
            Div grupo = new Div();
            grupo.addClassName("grupo");
            Div barras = new Div();
            barras.addClassName("barras");
            for (Serie s : series) {
                BigDecimal v = s.valores().get(i) == null ? BigDecimal.ZERO : s.valores().get(i);
                Div barra = new Div();
                barra.addClassNames("barra", "serie-" + s.color());
                barra.getStyle().set("height", porcentaje(v, max) + "%");
                barra.getElement().setAttribute("title", s.nombre() + " · " + etiquetas.get(i) + ": " + formato.apply(v));
                barras.add(barra);
            }
            Span etiqueta = new Span(etiquetas.get(i));
            etiqueta.addClassName("etiqueta-eje");
            grupo.add(barras, etiqueta);
            grafico.add(grupo);
        }

        Div leyenda = new Div();
        leyenda.addClassName("leyenda");
        for (Serie s : series) {
            Span punto = new Span();
            punto.addClassNames("punto", "serie-" + s.color());
            leyenda.add(new Span(punto, new Span(s.nombre())));
        }
        Div contenedor = new Div(grafico, leyenda);
        contenedor.addClassName("grafico");
        return contenedor;
    }

    /** Barras horizontales: una fila por etiqueta, con el valor a la derecha. */
    public static Div horizontales(List<Fila> filas, Function<BigDecimal, String> formato) {
        BigDecimal max = filas.stream().map(Fila::valor).max(BigDecimal::compareTo).orElse(BigDecimal.ZERO);
        Div grafico = new Div();
        grafico.addClassNames("grafico", "grafico-filas");
        for (Fila f : filas) {
            Span etiqueta = new Span(f.etiqueta());
            etiqueta.addClassName("etiqueta-fila");
            Div barra = new Div();
            barra.addClassNames("barra", f.tono().clase);
            barra.getStyle().set("width", porcentaje(f.valor(), max) + "%");
            Div pista = new Div(barra);
            pista.addClassName("pista");
            Span valor = new Span(formato.apply(f.valor()));
            valor.addClassName("valor-fila");
            Div fila = new Div(etiqueta, pista, valor);
            fila.addClassName("fila");
            grafico.add(fila);
        }
        return grafico;
    }

    private static String porcentaje(BigDecimal v, BigDecimal max) {
        if (max.signum() <= 0 || v.signum() <= 0) {
            return "0";
        }
        // minimo visible de 2% para que un valor pequeño no desaparezca
        BigDecimal p = v.multiply(BigDecimal.valueOf(100)).divide(max, 1, RoundingMode.HALF_UP);
        return p.max(BigDecimal.valueOf(2)).toPlainString();
    }
}
