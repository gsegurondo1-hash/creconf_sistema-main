package com.creconf.frontend.config;

import com.creconf.frontend.errores.ManejadorErrores;
import com.vaadin.flow.server.ServiceInitEvent;
import com.vaadin.flow.server.VaadinServiceInitListener;
import org.springframework.stereotype.Component;

import java.util.Locale;

/**
 * Registra el manejador global de errores en cada sesion de Vaadin y pone
 * la interfaz en español de Bolivia (formatos de numeros y fechas).
 */
@Component
public class ConfiguracionVaadin implements VaadinServiceInitListener {

    public static final Locale BOLIVIA = Locale.forLanguageTag("es-BO");

    @Override
    public void serviceInit(ServiceInitEvent event) {
        event.getSource().addSessionInitListener(
                sesion -> sesion.getSession().setErrorHandler(new ManejadorErrores()));
        event.getSource().addUIInitListener(ui -> {
            ui.getUI().setLocale(BOLIVIA);
            // V28: sin el codigo de la verificacion en dos pasos no se abre ninguna pantalla
            ui.getUI().addBeforeEnterListener(SegundoPaso::exigir);
        });
    }
}
