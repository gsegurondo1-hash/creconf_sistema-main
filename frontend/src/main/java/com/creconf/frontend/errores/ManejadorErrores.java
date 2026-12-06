package com.creconf.frontend.errores;

import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.NotificationVariant;
import com.vaadin.flow.server.ErrorEvent;
import com.vaadin.flow.server.ErrorHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Optional;

/**
 * Manejador GLOBAL de errores de la interfaz: cualquier excepcion que salga
 * de un boton, un dialogo o un Grid llega aqui. Los errores de negocio se
 * muestran tal cual (ya vienen en español desde los servicios); los fallos
 * inesperados se registran en el log y el usuario ve un aviso generico.
 * Asi las vistas no necesitan try/catch.
 */
public class ManejadorErrores implements ErrorHandler {

    private static final Logger log = LoggerFactory.getLogger(ManejadorErrores.class);

    @Override
    public void error(ErrorEvent event) {
        Throwable error = event.getThrowable();
        Optional<String> deNegocio = MensajesDeError.deNegocio(error);
        if (deNegocio.isEmpty()) {
            log.error("Error inesperado en la interfaz", error);
        }
        if (UI.getCurrent() != null) {
            mostrar(deNegocio.orElse(MensajesDeError.INESPERADO));
        }
    }

    public static void mostrar(String mensaje) {
        Notification n = Notification.show(mensaje, 7000, Notification.Position.TOP_CENTER);
        n.addThemeVariants(NotificationVariant.LUMO_ERROR);
    }
}
