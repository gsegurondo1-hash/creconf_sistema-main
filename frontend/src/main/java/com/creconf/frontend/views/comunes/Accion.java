package com.creconf.frontend.views.comunes;

import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.function.SerializableRunnable;

/**
 * Una accion de una fila (editar, verificar, anular...). Se define una sola
 * vez y se dibuja segun donde vaya: iconos en la tabla ({@link Ui#acciones}),
 * menu "⋯" en la tarjeta del celular ({@link Ui#menuAcciones}) o botones con
 * texto ({@link Ui#botones}).
 *
 * <pre>
 * Accion.de(VaadinIcon.EDIT, "Editar", () -&gt; abrir(c))
 * Accion.de(VaadinIcon.BAN, "Anular", () -&gt; anular(f)).peligro()
 * </pre>
 */
public record Accion(VaadinIcon icono, String texto, Ui.Tono tono, boolean habilitada, SerializableRunnable alElegir) {

    public static Accion de(VaadinIcon icono, String texto, SerializableRunnable alElegir) {
        return new Accion(icono, texto, null, true, alElegir);
    }

    /** Verde: la accion "buena" (verificar, aprobar, entregar). */
    public Accion exito() {
        return new Accion(icono, texto, Ui.Tono.EXITO, habilitada, alElegir);
    }

    /** Rojo: rechazar, anular, eliminar. */
    public Accion peligro() {
        return new Accion(icono, texto, Ui.Tono.ERROR, habilitada, alElegir);
    }

    public Accion habilitada(boolean si) {
        return new Accion(icono, texto, tono, si, alElegir);
    }
}
