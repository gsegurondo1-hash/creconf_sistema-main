package com.creconf.frontend.views.comunes;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;

import java.util.List;

/**
 * Tarjeta de una fila de lista en el celular (ver {@link Responsivo#tarjetas}):
 * titulo y menu "⋯" arriba, etiquetas de estado, pares etiqueta/valor y, al
 * final, notas y botones. Los datos vacios no se muestran.
 *
 * <pre>
 * new Tarjeta(p.nroHoja()).subtitulo(p.nombreCliente())
 *         .etiquetas(Estados.pedido(p.estadoPedido()))
 *         .dato("Total", Formatos.bs(p.totalPedido()))
 *         .acciones(acciones(p));
 * </pre>
 */
public class Tarjeta extends Div {

    private final Div cabecera = new Div();
    private final Div titulos = new Div();
    private Div etiquetas;
    private Div datos;

    public Tarjeta(String titulo) {
        this(texto(titulo, "tl-titulo"));
    }

    /** Titulo como componente (p. ej. un enlace al pedido). */
    public Tarjeta(Component titulo) {
        addClassName("tarjeta-lista");
        cabecera.addClassName("tl-cabecera");
        titulos.addClassName("tl-titulos");
        if (titulo instanceof Span s && !s.hasClassName("tl-titulo")) {
            s.addClassName("tl-titulo");
        }
        titulos.add(titulo);
        cabecera.add(titulos);
        add(cabecera);
    }

    /** Texto gris debajo del titulo (cliente, fecha...). */
    public Tarjeta subtitulo(String texto) {
        if (texto != null && !texto.isBlank()) {
            titulos.add(texto(texto, "tl-subtitulo"));
        }
        return this;
    }

    /** Etiquetas de color (estado del pedido, del pago...); las null se ignoran. */
    public Tarjeta etiquetas(Component... etiquetasDeEstado) {
        for (Component e : etiquetasDeEstado) {
            if (e == null) {
                continue;
            }
            if (etiquetas == null) {
                etiquetas = new Div();
                etiquetas.addClassName("tl-etiquetas");
                add(etiquetas);
            }
            etiquetas.add(e);
        }
        return this;
    }

    public Tarjeta dato(String etiqueta, String valor) {
        if (valor == null || valor.isBlank()) {
            return this;
        }
        return dato(etiqueta, texto(valor, null));
    }

    public Tarjeta dato(String etiqueta, Component valor) {
        if (valor == null) {
            return this;
        }
        if (datos == null) {
            datos = new Div();
            datos.addClassName("tl-datos");
            add(datos);
        }
        datos.add(texto(etiqueta, "tl-etiqueta"), new Div(valor));
        return this;
    }

    /** Texto largo (observaciones, motivo, falla), en todo el ancho. */
    public Tarjeta nota(String texto) {
        if (texto != null && !texto.isBlank()) {
            add(texto(texto, "tl-nota"));
        }
        return this;
    }

    /** Cualquier otro contenido en todo el ancho (barra de avance, enlace...). */
    public Tarjeta extra(Component componente) {
        if (componente != null) {
            add(componente);
        }
        return this;
    }

    /** Menu "⋯" arriba a la derecha con las acciones de la fila. */
    public Tarjeta acciones(List<Accion> acciones) {
        if (!acciones.isEmpty()) {
            cabecera.add(Ui.menuAcciones(acciones));
        }
        return this;
    }

    /** Acciones principales como botones grandes al pie (completar etapa, verificar pago...). */
    public Tarjeta botones(List<Accion> acciones) {
        if (!acciones.isEmpty()) {
            add(Ui.botones(acciones));
        }
        return this;
    }

    /** Un boton o etiqueta ya armado, al pie. */
    public Tarjeta pie(Component componente) {
        if (componente != null) {
            Div pie = new Div(componente);
            pie.addClassName("tl-pie");
            add(pie);
        }
        return this;
    }

    private static Span texto(String texto, String clase) {
        Span s = new Span(texto == null ? "" : texto);
        if (clase != null) {
            s.addClassName(clase);
        }
        return s;
    }
}
