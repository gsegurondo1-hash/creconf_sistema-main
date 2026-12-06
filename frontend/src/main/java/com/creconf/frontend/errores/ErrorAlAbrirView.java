package com.creconf.frontend.errores;

import com.creconf.backend.exception.RecursoNoEncontradoException;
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
import com.vaadin.flow.router.ParentLayout;
import jakarta.annotation.security.PermitAll;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Optional;

/**
 * Error al ABRIR una pantalla (p. ej. /pedidos/999 que no existe). Los errores
 * de botones y dialogos los muestra ManejadorErrores como notificacion; estos
 * ocurren antes de que la pantalla exista, asi que se muestran como pagina.
 */
@ParentLayout(MainLayout.class)
@PermitAll
public class ErrorAlAbrirView extends VerticalLayout implements HasErrorParameter<RuntimeException> {

    private static final Logger log = LoggerFactory.getLogger(ErrorAlAbrirView.class);

    @Override
    public int setErrorParameter(BeforeEnterEvent event, ErrorParameter<RuntimeException> parametro) {
        Throwable error = parametro.getCaughtException();
        Optional<String> deNegocio = MensajesDeError.deNegocio(error);
        if (deNegocio.isEmpty()) {
            log.error("Error inesperado al abrir {}", event.getLocation().getPath(), error);
        }
        removeAll();
        add(new H2("No se pudo abrir la pantalla"),
                new Paragraph(deNegocio.orElse(MensajesDeError.INESPERADO)),
                new Button("Ir al inicio", VaadinIcon.HOME.create(), e -> getUI().ifPresent(ui -> ui.navigate(InicioView.class))));
        return deNegocio.isPresent() && contiene(error, RecursoNoEncontradoException.class)
                ? HttpServletResponse.SC_NOT_FOUND
                : deNegocio.isPresent() ? HttpServletResponse.SC_BAD_REQUEST : HttpServletResponse.SC_INTERNAL_SERVER_ERROR;
    }

    private static boolean contiene(Throwable error, Class<? extends Throwable> tipo) {
        for (Throwable t = error; t != null; t = t.getCause() == t ? null : t.getCause()) {
            if (tipo.isInstance(t)) {
                return true;
            }
        }
        return false;
    }
}
