package com.creconf.frontend.views.comunes;

import com.creconf.backend.entity.TemaVisual;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.icon.VaadinIcon;

import java.util.function.Consumer;

/**
 * Tema claro / oscuro (Lumo "dark") de toda la aplicacion.
 *
 * - El tema se marca con theme="dark" en el elemento html; styles.css tiene la paleta de cada uno.
 * - Con sesion manda lo guardado en la base (usuario.tema_preferido, ver MainLayout).
 * - Sin sesion (inicio de sesion, recuperar contraseña) se usa lo ultimo elegido en ese navegador
 *   o, si nunca se eligio, el tema del sistema operativo.
 *   Cada cambio tambien se recuerda en el navegador (localStorage), para que la pantalla de
 *   inicio de sesion se vea igual que la ultima vez.
 */
public final class Tema {

    /** Clave en localStorage. Valores: "claro" | "oscuro" (los mismos de la base). */
    public static final String CLAVE = "creconf-tema";

    /**
     * Va en el head de cada pagina (CreconfApplication#configurePage): pinta el tema antes de dibujar.
     * Lo ultimo elegido en este navegador; si nunca se eligio, el tema del sistema operativo.
     */
    public static final String SCRIPT_INICIAL =
            "try{var t=localStorage.getItem('" + CLAVE + "');"
            + "if(t==='oscuro'||(t===null&&window.matchMedia&&window.matchMedia('(prefers-color-scheme: dark)').matches))"
            + "{document.documentElement.setAttribute('theme','dark');}}catch(e){}";

    private static final String APLICAR =
            "if($0==='oscuro'){document.documentElement.setAttribute('theme','dark');}"
            + "else{document.documentElement.removeAttribute('theme');}"
            + "try{localStorage.setItem('" + CLAVE + "',$0);}catch(e){}";

    private Tema() {
    }

    /** Pinta el tema en el navegador de esta sesion y lo recuerda en ese navegador. */
    public static void aplicar(UI ui, TemaVisual tema) {
        ui.getPage().executeJs(APLICAR, tema.getValorBd());
    }

    /**
     * Boton sol/luna. Muestra la luna en el tema claro (pasar a oscuro) y el sol en el oscuro.
     * Al tocarlo pinta el otro tema y avisa a quien lo usa (para guardarlo en la base si hay sesion).
     */
    public static class Boton extends Button {

        private TemaVisual actual;

        public Boton(TemaVisual inicial, Consumer<TemaVisual> alCambiar) {
            addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ICON);
            addClassName("boton-tema");
            mostrar(inicial);
            addClickListener(e -> {
                mostrar(actual.opuesto());
                e.getSource().getUI().ifPresent(ui -> aplicar(ui, actual));
                alCambiar.accept(actual);
            });
        }

        /** Cambia el icono sin tocar el tema (para cuando el tema inicial llega despues). */
        public final void mostrar(TemaVisual tema) {
            actual = tema;
            boolean oscuro = tema == TemaVisual.OSCURO;
            setIcon((oscuro ? VaadinIcon.SUN_O : VaadinIcon.MOON_O).create());
            String texto = oscuro ? "Cambiar a tema claro" : "Cambiar a tema oscuro";
            setAriaLabel(texto);
            setTooltipText(texto);
        }
    }
}
