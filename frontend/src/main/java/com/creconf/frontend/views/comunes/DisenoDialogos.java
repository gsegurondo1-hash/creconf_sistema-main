package com.creconf.frontend.views.comunes;

import com.creconf.backend.dto.Archivos;
import com.creconf.backend.dto.DisenoResponse;
import com.creconf.backend.dto.Disenos;
import com.creconf.backend.entity.EstadoDiseno;
import com.creconf.backend.service.DisenoService;
import com.creconf.frontend.views.Formatos;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.server.StreamResource;

import java.io.ByteArrayInputStream;
import java.util.List;

/**
 * Dialogos del diseño (V21) que usan la bandeja de Diseño y el detalle del pedido:
 * pautas del asesor (texto + imagenes de referencia), cargar la muestra como imagen
 * y el historial de versiones de la muestra. Las imagenes se sirven desde la sesion.
 */
public final class DisenoDialogos {

    private static final int MAX_MB = 10; // creconf.archivos.max-mb-imagen: luego se comprime

    private DisenoDialogos() {
    }

    /** Quien puede escribir las pautas: Ventas (Asesor) o Administrador, mientras el diseño no este aprobado. */
    public static boolean pautasEditables(DisenoResponse d, boolean esVentas) {
        return esVentas && d.estadoDiseno() != EstadoDiseno.APROBADO;
    }

    /**
     * Pautas del diseño. Si {@code editable}, el asesor escribe el texto y agrega o quita
     * imagenes de referencia; si no, solo se miran (el diseñador).
     */
    public static void pautas(DisenoService disenos, DisenoResponse d, boolean editable, Integer idUsuario, Runnable alCambiar) {
        TextArea texto = new TextArea("Lo que pidió el cliente");
        texto.setWidthFull();
        texto.addClassName("area-media");
        texto.setPlaceholder("Colores, ubicación del escudo, tipografía, números, referencias de otros clubes…");
        texto.setValue(d.pautasTexto() == null ? "" : d.pautasTexto());
        texto.setReadOnly(!editable);

        Div galeria = new Div();
        galeria.addClassName("galeria-imagenes");
        Runnable[] pintar = new Runnable[1];
        pintar[0] = () -> {
            galeria.removeAll();
            List<Disenos.PautaImagen> imagenes = disenos.pautasImagen(d.idDiseno());
            if (imagenes.isEmpty()) {
                galeria.add(textoAyuda(editable ? "Aún no hay imágenes de referencia." : "Sin imágenes de referencia."));
            }
            for (Disenos.PautaImagen img : imagenes) {
                Div celda = miniatura(disenos, d.idDiseno(), img.idArchivo(), img.nombre(),
                        (img.subidaPor() == null ? "" : img.subidaPor() + " · ") + Formatos.fechaHora(img.fecha()));
                if (editable) {
                    Button quitar = new Button(VaadinIcon.TRASH.create(), e -> {
                        disenos.quitarPautaImagen(img.idPautaImagen());
                        pintar[0].run();
                        alCambiar.run();
                    });
                    quitar.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ERROR, ButtonVariant.LUMO_SMALL);
                    quitar.setAriaLabel("Quitar " + img.nombre());
                    quitar.setTooltipText("Quitar esta referencia");
                    celda.add(quitar);
                }
                galeria.add(celda);
            }
        };
        pintar[0].run();

        VerticalLayout contenido = new VerticalLayout(texto, subtitulo("Imágenes de referencia"), galeria);
        contenido.setPadding(false);
        String titulo = "Pautas del diseño · " + d.nroDiseno() + " (" + d.nroHoja() + ")";

        if (!editable) {
            Ui.ver(titulo, contenido).addClassName("dialogo-ancho");
            return;
        }
        CampoImagen nueva = new CampoImagen("Agregar una imagen de referencia", MAX_MB);
        Button agregar = Ui.secundario("Agregar a las referencias", VaadinIcon.PLUS, e -> {
            Archivos.Subido img = nueva.getValor();
            if (img == null) {
                Ui.aviso("Primero elige o pega una imagen");
                return;
            }
            disenos.agregarPautaImagen(d.idDiseno(), img, idUsuario);
            nueva.limpiar();
            pintar[0].run();
            alCambiar.run();
        });
        contenido.add(nueva, agregar);
        Ui.dialogo(titulo, contenido, "Guardar pautas", () -> {
            disenos.guardarPautas(d.idDiseno(), texto.getValue());
            Ui.exito("Pautas guardadas");
            alCambiar.run();
        }).addClassName("dialogo-ancho");
    }

    /** El diseñador carga la muestra como imagen: queda como nueva version y se avisa al asesor. */
    public static void cargarMuestra(DisenoService disenos, DisenoResponse d, Integer idUsuario, Runnable alCambiar) {
        CampoImagen imagen = new CampoImagen("Imagen de la muestra", MAX_MB);
        TextArea comentario = new TextArea("Comentario para el asesor (opcional)");
        comentario.setWidthFull();
        comentario.setPlaceholder("Qué cambió en esta versión…");
        VerticalLayout contenido = new VerticalLayout(
                Ui.ayuda("Será la versión " + (d.versionMuestra() + 1) + ". El asesor recibe un aviso para mostrársela al cliente."),
                imagen, comentario);
        contenido.setPadding(false);
        Ui.dialogo("Cargar muestra · " + d.nroDiseno(), contenido, "Cargar muestra", () -> {
            if (imagen.getValor() == null) {
                Ui.aviso("Elige, arrastra o pega la imagen de la muestra");
                throw Ui.incompleto();
            }
            DisenoResponse r = disenos.subirMuestraImagen(d.idDiseno(), imagen.getValor(), comentario.getValue(), idUsuario);
            Ui.exito("Muestra v" + r.versionMuestra() + " cargada; se avisó al asesor");
            alCambiar.run();
        });
    }

    /** Versiones de la muestra, la mas nueva primero (con el link de antes de V21 si lo hay). */
    public static void muestras(DisenoService disenos, DisenoResponse d) {
        Div lista = new Div();
        lista.addClassName("galeria-imagenes");
        List<Disenos.Muestra> versiones = disenos.muestras(d.idDiseno());
        for (Disenos.Muestra m : versiones) {
            Div celda = miniatura(disenos, d.idDiseno(), m.idArchivo(), "Versión " + m.version(),
                    (m.subidaPor() == null ? "" : m.subidaPor() + " · ") + Formatos.fechaHora(m.fecha()));
            if (m.comentario() != null) {
                Span c = new Span("«" + m.comentario() + "»");
                c.addClassName("texto-ayuda");
                celda.add(c);
            }
            if (m.version() == d.versionMuestra()) {
                celda.addComponentAsFirst(Ui.etiqueta("Actual", Ui.Tono.EXITO));
            }
            lista.add(celda);
        }
        VerticalLayout contenido = new VerticalLayout();
        contenido.setPadding(false);
        if (versiones.isEmpty() && d.archivoMuestraUrl() == null) {
            contenido.add(Ui.ayuda("Aún no hay muestras."));
        }
        if (!versiones.isEmpty()) {
            contenido.add(lista);
        }
        if (d.archivoMuestraUrl() != null) {
            contenido.add(Ui.dato("Enlace anterior", new com.vaadin.flow.component.html.Anchor(d.archivoMuestraUrl(),
                    "Abrir enlace", com.vaadin.flow.component.html.AnchorTarget.BLANK)));
        }
        if (d.observacionesCliente() != null) {
            contenido.add(Ui.dato("Último pedido de cambios", d.observacionesCliente()));
        }
        Ui.ver("Muestras · " + d.nroDiseno() + " (" + d.nroHoja() + ")", contenido).addClassName("dialogo-ancho");
    }

    /** Componente para la ficha/tabla: "Ver v2" si hay muestra en imagen, el link de antes o "—". */
    public static Component enlaceMuestra(DisenoService disenos, DisenoResponse d) {
        if (d.idArchivoMuestra() == null && d.archivoMuestraUrl() == null) {
            return new Span("—");
        }
        Button b = new Button(d.versionMuestra() > 0 ? "Ver v" + d.versionMuestra() : "Ver enlace",
                VaadinIcon.PICTURE.create(), e -> muestras(disenos, d));
        b.addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE);
        return b;
    }

    // ------------------------------------------------------------------

    private static Div miniatura(DisenoService disenos, Integer idDiseno, Integer idArchivo, String titulo, String pie) {
        StreamResource recurso = new StreamResource("img-" + idArchivo,
                () -> new ByteArrayInputStream(disenos.imagen(idDiseno, idArchivo).datos()));
        Image img = new Image(recurso, titulo);
        img.addClassName("miniatura-diseno");
        img.getElement().setAttribute("role", "button");
        img.getElement().setAttribute("tabindex", "0");
        img.getElement().setAttribute("title", "Ver en grande");
        img.addClickListener(e -> VisorImagen.abrir(titulo, disenos.imagen(idDiseno, idArchivo)));
        Span nombre = new Span(titulo);
        nombre.addClassName("miniatura-titulo");
        Div celda = new Div(img, nombre, textoAyuda(pie));
        celda.addClassName("miniatura-celda");
        return celda;
    }

    private static Span subtitulo(String texto) {
        Span s = new Span(texto);
        s.addClassName("campo-imagen-etiqueta");
        return s;
    }

    private static Span textoAyuda(String texto) {
        Span s = new Span(texto);
        s.addClassName("texto-ayuda");
        return s;
    }
}
