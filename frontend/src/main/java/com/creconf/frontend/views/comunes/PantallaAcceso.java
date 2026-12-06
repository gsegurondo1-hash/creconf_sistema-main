package com.creconf.frontend.views.comunes;

import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.component.html.Span;

/**
 * Marco de las pantallas sin sesion (inicio de sesion, recuperar y restablecer la contraseña),
 * segun el diseño del Figma "CRECONF – Rediseño 2026" (pagina Plantillas, inicio de sesion):
 * una sola columna centrada con el isotipo suave, la palabra CRECONF y debajo el contenido
 * (360 px de ancho en PC; todo el ancho menos 16 px por lado en el celular).
 *
 * El tema (claro u oscuro) es el ultimo que se uso en ese navegador o, si nunca se eligio,
 * el del sistema operativo (ver Tema.SCRIPT_INICIAL). Cada pantalla pone su contenido en
 * {@link #tarjeta()}.
 */
public class PantallaAcceso extends Div {

    private final Div contenido = new Div();

    public PantallaAcceso() {
        addClassName("pantalla-acceso");

        Image isotipo = new Image("images/isotipo-suave.png", "");
        isotipo.addClassName("isotipo-acceso");
        Span nombre = new Span("CRECONF");
        nombre.addClassName("nombre-marca");
        Div marca = new Div(isotipo, nombre);
        marca.addClassName("marca-acceso");

        contenido.addClassName("tarjeta-acceso");
        Div columna = new Div(marca, contenido);
        columna.addClassName("columna-acceso");
        add(columna);
    }

    /** Donde va el formulario de cada pantalla. */
    protected Div tarjeta() {
        return contenido;
    }
}
