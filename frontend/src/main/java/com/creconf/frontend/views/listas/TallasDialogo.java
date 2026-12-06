package com.creconf.frontend.views.listas;

import com.creconf.backend.dto.Listas;
import com.creconf.backend.entity.MoldeLista;
import com.creconf.backend.service.ListaConfirmadaService;
import com.creconf.frontend.views.comunes.Ui;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.tabs.TabSheet;
import com.vaadin.flow.component.textfield.TextField;

import java.util.List;

/**
 * Catalogo de tallas por molde (V23): agregar, renombrar, ordenar, ocultar/mostrar y eliminar
 * (solo si nunca se uso). Lo usan el Administrador y el Coordinador de listas. Las listas ya
 * confirmadas conservan el nombre de talla con el que se confirmaron.
 */
final class TallasDialogo {

    private final ListaConfirmadaService listas;
    private final TabSheet moldes = new TabSheet();

    private TallasDialogo(ListaConfirmadaService listas) {
        this.listas = listas;
    }

    static void abrir(ListaConfirmadaService listas) {
        new TallasDialogo(listas).mostrar();
    }

    private void mostrar() {
        moldes.setWidthFull();
        for (MoldeLista m : MoldeLista.values()) {
            Div panel = new Div();
            panel.addClassName("tallas-panel");
            moldes.add(m.getValorBd(), panel);
        }
        dibujar();
        VerticalLayout contenido = new VerticalLayout(
                Ui.ayuda("Las tallas visibles aparecen al cargar una lista, en este orden. Ocultar una talla la quita de las "
                        + "listas nuevas sin tocar las ya confirmadas; solo se eliminan las que nunca se usaron. "
                        + "Si renombras una talla, las listas ya confirmadas conservan el nombre anterior."),
                moldes);
        contenido.setPadding(false);
        Ui.ver("Tallas por molde", contenido).addClassName("dialogo-ancho");
    }

    /** Redibuja los tres moldes (despues de cada cambio), quedandose en la misma pestaña. */
    private void dibujar() {
        List<Listas.Talla> todas = listas.tallas(true);
        for (int i = 0; i < MoldeLista.values().length; i++) {
            MoldeLista m = MoldeLista.values()[i];
            Div panel = (Div) moldes.getComponent(moldes.getTabAt(i));
            panel.removeAll();
            List<Listas.Talla> delMolde = todas.stream().filter(t -> t.molde() == m).toList();
            moldes.getTabAt(i).setLabel(m.getValorBd() + " (" + delMolde.stream().filter(Listas.Talla::habilitada).count() + ")");
            for (int k = 0; k < delMolde.size(); k++) {
                panel.add(fila(delMolde.get(k), k == 0, k == delMolde.size() - 1));
            }
            TextField nueva = new TextField();
            nueva.setPlaceholder(m == MoldeLista.NINO ? "Nueva talla (ej.: 1, 18)" : "Nueva talla (ej.: 5XL)");
            nueva.setAriaLabel("Nueva talla para " + m.getValorBd());
            nueva.setMaxLength(10);
            Button agregar = Ui.primario("Agregar", VaadinIcon.PLUS, e -> {
                if (nueva.getValue().isBlank()) {
                    nueva.setInvalid(true);
                    return;
                }
                Listas.Talla t = listas.agregarTalla(m, nueva.getValue());
                Ui.exito("Talla " + t.nombre() + " agregada a " + m.getValorBd());
                dibujar();
            });
            panel.add(Ui.filaCampos(nueva, agregar));
        }
    }

    private Div fila(Listas.Talla t, boolean primera, boolean ultima) {
        Span nombre = new Span(t.nombre());
        nombre.addClassName("talla-nombre");
        Div textos = new Div(nombre);
        textos.addClassName("talla-textos");
        if (!t.habilitada()) {
            textos.add(Ui.etiqueta("Oculta", Ui.Tono.APAGADO));
        }
        Span usos = new Span(t.usos() == 0 ? "sin usar" : "en " + t.usos() + (t.usos() == 1 ? " lista" : " listas"));
        usos.addClassName("texto-ayuda");
        textos.add(usos);

        Button subir = icono(VaadinIcon.ARROW_UP, "Subir " + t.nombre(), () -> listas.moverTalla(t.idTalla(), true));
        subir.setEnabled(!primera);
        Button bajar = icono(VaadinIcon.ARROW_DOWN, "Bajar " + t.nombre(), () -> listas.moverTalla(t.idTalla(), false));
        bajar.setEnabled(!ultima);
        Button renombrar = icono(VaadinIcon.EDIT, "Renombrar " + t.nombre(), () -> renombrar(t));
        Button visible = icono(t.habilitada() ? VaadinIcon.EYE_SLASH : VaadinIcon.EYE,
                (t.habilitada() ? "Ocultar " : "Mostrar ") + t.nombre(),
                () -> listas.mostrarTalla(t.idTalla(), !t.habilitada()));
        Button eliminar = icono(VaadinIcon.TRASH, "Eliminar " + t.nombre(), () -> Ui.confirmar("Eliminar talla " + t.nombre(),
                "Se quita del molde " + t.molde().getValorBd() + ". Nunca se usó en una lista.", "Eliminar", () -> {
                    listas.eliminarTalla(t.idTalla());
                    dibujar();
                }));
        eliminar.addThemeVariants(ButtonVariant.LUMO_ERROR);
        eliminar.setEnabled(t.usos() == 0);
        if (t.usos() > 0) {
            eliminar.setTooltipText("Ya se usó: ocúltala en lugar de eliminarla");
        }
        Div botones = new Div(subir, bajar, renombrar, visible, eliminar);
        botones.addClassName("talla-botones");
        Div fila = new Div(textos, botones);
        fila.addClassName("talla-fila");
        if (!t.habilitada()) {
            fila.addClassName("oculta");
        }
        return fila;
    }

    private void renombrar(Listas.Talla t) {
        TextField nombre = new TextField("Nuevo nombre");
        nombre.setValue(t.nombre());
        nombre.setMaxLength(10);
        nombre.setWidthFull();
        Ui.dialogo("Renombrar talla " + t.nombre() + " · " + t.molde().getValorBd(), nombre, "Guardar", () -> {
            if (nombre.getValue().isBlank()) {
                nombre.setInvalid(true);
                throw Ui.incompleto();
            }
            listas.renombrarTalla(t.idTalla(), nombre.getValue());
            Ui.exito("Talla renombrada");
            dibujar();
        }).addClassName("dialogo-angosto");
    }

    /** Boton de icono que hace la accion y redibuja (la eliminacion redibuja al confirmar). */
    private Button icono(VaadinIcon icono, String descripcion, Runnable accion) {
        Button b = new Button(icono.create(), e -> {
            accion.run();
            dibujar();
        });
        b.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ICON);
        b.setAriaLabel(descripcion);
        b.setTooltipText(descripcion);
        return b;
    }
}
