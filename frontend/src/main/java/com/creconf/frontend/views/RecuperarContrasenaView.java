package com.creconf.frontend.views;

import com.creconf.backend.service.RecuperacionService;
import com.creconf.frontend.views.comunes.Ui;
import com.vaadin.flow.component.Key;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.Div;
import com.creconf.frontend.views.comunes.PantallaAcceso;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.textfield.EmailField;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouterLink;
import com.vaadin.flow.server.auth.AnonymousAllowed;

/**
 * "¿Olvidaste tu contraseña?": se escribe el correo y, si esta registrado,
 * llega un enlace para elegir una nueva. La respuesta en pantalla es SIEMPRE
 * la misma, exista o no el correo.
 */
@Route("recuperar-contrasena")
@PageTitle("Recuperar contraseña | CRECONF")
@AnonymousAllowed
public class RecuperarContrasenaView extends PantallaAcceso {

    public RecuperarContrasenaView(RecuperacionService recuperacion) {
        EmailField correo = new EmailField("Correo electrónico");
        correo.setWidthFull();
        correo.setRequiredIndicatorVisible(true);
        correo.setErrorMessage("Escribe un correo válido");
        correo.setAutofocus(true);

        Div formulario = new Div();
        formulario.addClassName("contenido-acceso");

        Button enviar = Ui.primario("Enviar enlace", VaadinIcon.ENVELOPE, e -> {
            if (correo.isEmpty() || correo.isInvalid()) {
                correo.setInvalid(true);
                return;
            }
            recuperacion.solicitar(correo.getValue());
            formulario.removeAll();
            formulario.add(new H3("Revisa tu correo"),
                    new Paragraph(RecuperacionService.RESPUESTA_SOLICITUD + " para elegir una contraseña nueva."),
                    Ui.ayuda("Si no llega en unos minutos, revisa la carpeta de correo no deseado."),
                    new RouterLink("Volver a iniciar sesión", LoginView.class));
        });
        enviar.setWidthFull();
        enviar.addClickShortcut(Key.ENTER);

        formulario.add(new H3("Recuperar contraseña"),
                Ui.ayuda("Escribe el correo con el que inicias sesión y te enviaremos un enlace."),
                correo, enviar, new RouterLink("Volver a iniciar sesión", LoginView.class));

        tarjeta().add(formulario);
    }
}
