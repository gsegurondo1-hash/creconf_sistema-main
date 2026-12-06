package com.creconf.frontend.views;

import com.creconf.backend.seguridad.PoliticaContrasena;
import com.creconf.backend.service.RecuperacionService;
import com.creconf.frontend.views.comunes.Ui;
import com.vaadin.flow.component.Key;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.Div;
import com.creconf.frontend.views.comunes.PantallaAcceso;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.textfield.PasswordField;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouterLink;
import com.vaadin.flow.server.auth.AnonymousAllowed;

/**
 * Destino del enlace del correo (/restablecer-contrasena?token=...): pide la
 * contraseña nueva dos veces. Si el enlace vencio o ya se uso, lo dice y
 * ofrece pedir otro.
 */
@Route("restablecer-contrasena")
@PageTitle("Nueva contraseña | CRECONF")
@AnonymousAllowed
public class RestablecerContrasenaView extends PantallaAcceso implements BeforeEnterObserver {

    private final RecuperacionService recuperacion;
    private final Div panel = new Div();

    public RestablecerContrasenaView(RecuperacionService recuperacion) {
        this.recuperacion = recuperacion;
        panel.addClassName("contenido-acceso");

        tarjeta().add(panel);
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        String token = event.getLocation().getQueryParameters().getParameters()
                .getOrDefault("token", java.util.List.of()).stream().findFirst().orElse("");
        panel.removeAll();
        if (recuperacion.enlaceVigente(token)) {
            mostrarFormulario(token);
        } else {
            mostrarEnlaceInvalido();
        }
    }

    private void mostrarFormulario(String token) {
        PasswordField nueva = new PasswordField("Contraseña nueva");
        nueva.setWidthFull();
        nueva.setHelperText("Mínimo 8 caracteres, con al menos una letra y un número.");
        nueva.setAutofocus(true);
        PasswordField repetir = new PasswordField("Repite la contraseña");
        repetir.setWidthFull();

        Button guardar = Ui.primario("Guardar contraseña", VaadinIcon.CHECK, e -> {
            nueva.setInvalid(!PoliticaContrasena.cumple(nueva.getValue()));
            nueva.setErrorMessage(PoliticaContrasena.MENSAJE);
            repetir.setInvalid(!nueva.getValue().equals(repetir.getValue()));
            repetir.setErrorMessage("Las dos contraseñas no coinciden");
            if (nueva.isInvalid() || repetir.isInvalid()) {
                return;
            }
            recuperacion.restablecer(token, nueva.getValue());
            panel.removeAll();
            panel.add(new H3("Contraseña guardada"),
                    new Paragraph("Ya puedes iniciar sesión con tu contraseña nueva."),
                    new RouterLink("Ir a iniciar sesión", LoginView.class));
        });
        guardar.setWidthFull();
        guardar.addClickShortcut(Key.ENTER);

        panel.add(new H3("Elige tu contraseña nueva"), nueva, repetir, guardar);
    }

    private void mostrarEnlaceInvalido() {
        panel.add(new H3("Este enlace ya no sirve"),
                new Paragraph("El enlace venció o ya fue usado. Por seguridad, cada enlace vale poco tiempo "
                        + "y se puede usar una sola vez."),
                new RouterLink("Pedir otro enlace", RecuperarContrasenaView.class),
                new Paragraph(),
                new RouterLink("Volver a iniciar sesión", LoginView.class));
    }
}
