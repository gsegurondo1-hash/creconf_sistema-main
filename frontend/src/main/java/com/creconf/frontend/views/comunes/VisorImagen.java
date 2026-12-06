package com.creconf.frontend.views.comunes;

import com.creconf.backend.dto.Archivos;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.server.StreamResource;

import java.io.ByteArrayInputStream;

/**
 * Muestra una imagen guardada (comprobante, pauta, muestra) en un dialogo, con un enlace para
 * descargarla. La imagen se sirve desde la sesion de quien la mira (no hay enlaces publicos):
 * solo la ve quien pudo abrir la pantalla.
 */
public final class VisorImagen {

    private VisorImagen() {
    }

    public static void abrir(String titulo, Archivos.Contenido archivo) {
        String nombre = archivo.nombre() == null ? "imagen-" + archivo.idArchivo() : archivo.nombre();
        StreamResource recurso = new StreamResource(nombre, () -> new ByteArrayInputStream(archivo.datos()));
        recurso.setContentType(archivo.tipoMime());

        Image img = new Image(recurso, titulo);
        img.addClassName("visor-imagen");
        Anchor descargar = new Anchor(recurso, "Descargar imagen");
        descargar.getElement().setAttribute("download", true);
        Div contenido = new Div(img, descargar);
        contenido.addClassName("visor-imagen-contenido");
        Ui.ver(titulo, contenido).addClassName("dialogo-ancho");
    }
}
