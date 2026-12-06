package com.creconf.frontend.views.comunes;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.textfield.TextField;

/**
 * Teclado adecuado en el celular para cada tipo de campo, sin tocar cada
 * pantalla: montos (BigDecimalField) abren el teclado decimal, cantidades
 * (IntegerField) el numerico, correos (EmailField) el de correo y los telefonos
 * ({@link #telefono}) el de telefono. Se instala una vez, en MainLayout.
 */
public final class Teclados {

    private static final String CLASE_TELEFONO = "campo-telefono";

    /**
     * Pone inputmode en el &lt;input&gt; de cada campo en cuanto aparece en la
     * pagina (tambien dentro de los dialogos). No cambia el valor ni la validacion.
     */
    private static final String INSTALAR = """
            if (window.__creconfTeclados) return;
            window.__creconfTeclados = true;
            const modos = [
              ['vaadin-big-decimal-field > input', 'decimal'],
              ['vaadin-integer-field > input', 'numeric'],
              ['vaadin-email-field > input', 'email'],
              ['vaadin-text-field.%s > input', 'tel']
            ];
            const marcar = raiz => modos.forEach(([selector, modo]) =>
                raiz.querySelectorAll(selector).forEach(i => {
                  if (!i.hasAttribute('inputmode')) i.setAttribute('inputmode', modo);
                  if (modo === 'tel') i.setAttribute('autocomplete', 'tel');
                }));
            marcar(document);
            new MutationObserver(cambios => {
              for (const c of cambios) for (const n of c.addedNodes) {
                if (n.nodeType !== 1) continue;
                if (n.tagName === 'INPUT') { if (n.parentElement) marcar(n.parentElement); }
                else if (n.querySelector('input')) marcar(n);
              }
            }).observe(document.body, { childList: true, subtree: true });
            """.formatted(CLASE_TELEFONO);

    private Teclados() {
    }

    /** Lo llama MainLayout una vez: vale para todas las pantallas y dialogos. */
    public static void instalar(Component marco) {
        marco.getElement().executeJs(INSTALAR);
    }

    /** Campo de telefono: en el celular abre el teclado de telefono. */
    public static TextField telefono(String etiqueta) {
        TextField t = new TextField(etiqueta);
        t.addClassName(CLASE_TELEFONO);
        return t;
    }
}
