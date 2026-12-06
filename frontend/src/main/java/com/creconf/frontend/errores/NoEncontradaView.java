package com.creconf.frontend.errores;

import com.creconf.frontend.views.InicioView;
import com.creconf.frontend.views.MainLayout;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.ErrorParameter;
import com.vaadin.flow.router.HasErrorParameter;
import com.vaadin.flow.router.NotFoundException;
import com.vaadin.flow.router.ParentLayout;
import jakarta.annotation.security.PermitAll;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Ruta inexistente o sin permiso. Vaadin trata "sin permiso" igual que "no
 * existe" (para no revelar que pantallas hay), asi que un solo mensaje cubre ambos.
 */
@ParentLayout(MainLayout.class)
@PermitAll
public class NoEncontradaView extends VerticalLayout implements HasErrorParameter<NotFoundException> {

    @Override
    public int setErrorParameter(BeforeEnterEvent event, ErrorParameter<NotFoundException> parametro) {
        removeAll();
        add(new H2("Pantalla no disponible"),
                new Paragraph("La dirección «/" + event.getLocation().getPath()
                        + "» no existe o tu cuenta no tiene permiso para abrirla. Usa el menú para elegir otra pantalla."),
                new Button("Ir al inicio", VaadinIcon.HOME.create(), e -> getUI().ifPresent(ui -> ui.navigate(InicioView.class))));
        return HttpServletResponse.SC_NOT_FOUND;
    }
}
