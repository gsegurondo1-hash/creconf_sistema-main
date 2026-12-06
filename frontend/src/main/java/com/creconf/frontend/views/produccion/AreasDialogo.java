package com.creconf.frontend.views.produccion;

import com.creconf.backend.dto.Taller;
import com.creconf.backend.service.TallerService;
import com.creconf.frontend.views.comunes.Ui;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.BigDecimalField;
import com.vaadin.flow.component.textfield.TextField;

import java.util.List;

/**
 * Flujo del taller (solo Administrador): areas en orden con su meta de horas. Agregar, editar, ordenar,
 * ocultar y eliminar (si ningun pedido la uso). Los pedidos ya en el taller conservan su flujo.
 */
final class AreasDialogo {

    private final TallerService taller;
    private final Runnable alCambiar;
    private final Div lista = new Div();

    private AreasDialogo(TallerService taller, Runnable alCambiar) {
        this.taller = taller;
        this.alCambiar = alCambiar;
    }

    static void abrir(TallerService taller, Runnable alCambiar) {
        new AreasDialogo(taller, alCambiar).mostrar();
    }

    private void mostrar() {
        lista.addClassName("tallas-panel");
        dibujar();
        Button agregar = Ui.primario("Agregar área", VaadinIcon.PLUS, e -> editar(null));
        VerticalLayout contenido = new VerticalLayout(
                Ui.ayuda("Orden en que los pedidos pasan por el taller y la meta de horas de cada área (sin meta no se mide "
                        + "la demora). Los pedidos que ya entraron al taller terminan con el flujo con que empezaron."),
                lista, agregar);
        contenido.setPadding(false);
        Ui.ver("Flujo del taller", contenido).addClassName("dialogo-ancho");
    }

    private void dibujar() {
        lista.removeAll();
        List<Taller.Area> areas = taller.areas(true);
        for (int i = 0; i < areas.size(); i++) {
            Taller.Area a = areas.get(i);
            Span nombre = new Span((i + 1) + ". " + a.nombre());
            nombre.addClassName("talla-nombre");
            Div textos = new Div(nombre);
            textos.addClassName("talla-textos");
            if (!a.habilitada()) {
                textos.add(Ui.etiqueta("Oculta", Ui.Tono.APAGADO));
            }
            Span meta = new Span(a.metaHoras() == null ? "sin meta" : "meta " + TableroTaller.duracion(a.metaHoras()));
            meta.addClassName("texto-ayuda");
            textos.add(meta);

            Button subir = icono(VaadinIcon.ARROW_UP, "Subir " + a.nombre(), () -> taller.moverArea(a.idArea(), true));
            subir.setEnabled(i > 0);
            Button bajar = icono(VaadinIcon.ARROW_DOWN, "Bajar " + a.nombre(), () -> taller.moverArea(a.idArea(), false));
            bajar.setEnabled(i < areas.size() - 1);
            Button editar = icono(VaadinIcon.EDIT, "Editar " + a.nombre(), () -> editar(a));
            Button visible = icono(a.habilitada() ? VaadinIcon.EYE_SLASH : VaadinIcon.EYE,
                    (a.habilitada() ? "Ocultar " : "Mostrar ") + a.nombre(), () -> taller.mostrarArea(a.idArea(), !a.habilitada()));
            Button eliminar = icono(VaadinIcon.TRASH, "Eliminar " + a.nombre(), () -> Ui.confirmar("Eliminar área " + a.nombre(),
                    "Se quita del flujo. Ningún pedido pasó por ella.", "Eliminar", () -> {
                        taller.eliminarArea(a.idArea());
                        dibujar();
                        alCambiar.run();
                    }));
            eliminar.addThemeVariants(ButtonVariant.LUMO_ERROR);
            eliminar.setEnabled(a.usos() == 0);
            if (a.usos() > 0) {
                eliminar.setTooltipText("Ya la usaron pedidos: ocúltala en lugar de eliminarla");
            }
            Div botones = new Div(subir, bajar, editar, visible, eliminar);
            botones.addClassName("talla-botones");
            Div fila = new Div(textos, botones);
            fila.addClassName("talla-fila");
            if (!a.habilitada()) {
                fila.addClassName("oculta");
            }
            lista.add(fila);
        }
    }

    private void editar(Taller.Area a) {
        TextField nombre = new TextField("Nombre del área");
        nombre.setMaxLength(60);
        BigDecimalField meta = new BigDecimalField("Meta (horas)");
        meta.setHelperText("Vacío = sin meta. Ej.: 8 o 1,5");
        if (a != null) {
            nombre.setValue(a.nombre());
            meta.setValue(a.metaHoras());
        }
        FormLayout form = Ui.columnas(new FormLayout(nombre, meta), 2);
        Ui.dialogo(a == null ? "Agregar área" : "Editar área " + a.nombre(), form, "Guardar", () -> {
            if (nombre.getValue().isBlank()) {
                nombre.setInvalid(true);
                throw Ui.incompleto();
            }
            if (a == null) {
                taller.agregarArea(nombre.getValue(), meta.getValue());
            } else {
                taller.editarArea(a.idArea(), nombre.getValue(), meta.getValue());
            }
            Ui.exito("Flujo del taller actualizado");
            dibujar();
            alCambiar.run();
        }).addClassName("dialogo-angosto");
    }

    private Button icono(VaadinIcon icono, String descripcion, Runnable accion) {
        Button b = new Button(icono.create(), e -> {
            accion.run();
            dibujar();
            alCambiar.run();
        });
        b.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ICON);
        b.setAriaLabel(descripcion);
        b.setTooltipText(descripcion);
        return b;
    }
}
