package com.creconf.frontend.views.cuenta;

import com.creconf.backend.dto.UsuarioResponse;
import com.creconf.backend.seguridad.PoliticaContrasena;
import com.creconf.backend.service.UsuarioService;
import com.creconf.frontend.seguridad.UsuarioActual;
import com.creconf.frontend.views.MainLayout;
import com.creconf.frontend.views.comunes.*;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.PasswordField;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import jakarta.annotation.security.PermitAll;

/** CU05 Gestionar perfil y contraseña: cada usuario actualiza sus datos y cambia su contraseña. */
@Route(value = "mi-cuenta", layout = MainLayout.class)
@PageTitle("Mi cuenta | CRECONF")
@PermitAll
public class MiCuentaView extends VerticalLayout {

    public MiCuentaView(UsuarioService usuarios, UsuarioActual usuarioActual,
                        com.creconf.backend.service.MfaService mfa) {
        setWidthFull();
        setMaxWidth("980px");
        UsuarioResponse yo = usuarios.buscarPorId(usuarioActual.idUsuario());

        // ------------------------------------------------ perfil
        TextField nombre = new TextField("Nombre");
        nombre.setValue(yo.nombre());
        nombre.setRequiredIndicatorVisible(true);
        TextField correo = new TextField("Correo electrónico (para iniciar sesión)");
        correo.setValue(yo.email());
        correo.setReadOnly(true);
        TextField telefono = Teclados.telefono("Teléfono");
        telefono.setValue(yo.telefono() == null ? "" : yo.telefono());
        TextField direccion = new TextField("Dirección");
        direccion.setValue(yo.direccion() == null ? "" : yo.direccion());
        FormLayout perfil = new FormLayout(nombre, correo, telefono, direccion);
        perfil.setColspan(direccion, 2);
        Button actualizar = Ui.primario("Actualizar datos", VaadinIcon.CHECK, e -> {
            if (nombre.getValue().isBlank()) {
                nombre.setInvalid(true);
                return;
            }
            usuarios.actualizarPerfil(yo.idUsuario(), nombre.getValue(), telefono.getValue(), direccion.getValue());
            Ui.exito("Datos actualizados. El nombre de la barra superior cambia al volver a iniciar sesión.");
        });

        // ------------------------------------------------ contraseña
        PasswordField actual = new PasswordField("Contraseña actual");
        PasswordField nueva = new PasswordField("Nueva contraseña (mín. 10, con letra y número)");
        PasswordField repetir = new PasswordField("Confirmar nueva contraseña");
        FormLayout clave = new FormLayout(actual, nueva, repetir);
        Ui.columnas(clave, 3);
        Button cambiar = Ui.primario("Cambiar contraseña", VaadinIcon.KEY, e -> {
            actual.setInvalid(actual.isEmpty());
            nueva.setInvalid(!PoliticaContrasena.cumple(nueva.getValue()));
            nueva.setErrorMessage(PoliticaContrasena.MENSAJE);
            repetir.setInvalid(!nueva.getValue().equals(repetir.getValue()));
            repetir.setErrorMessage("No coincide con la nueva");
            if (actual.isInvalid() || nueva.isInvalid() || repetir.isInvalid()) {
                return;
            }
            usuarios.cambiarPassword(yo.idUsuario(), actual.getValue(), nueva.getValue());
            actual.clear();
            nueva.clear();
            repetir.clear();
            Ui.exito("Contraseña cambiada. Úsala la próxima vez que inicies sesión.");
        });

        add(Ui.encabezado("Mi cuenta"),
                panel(new H3("Mi perfil"), perfil, actualizar),
                panel(new H3("Cambiar contraseña"), Ui.ayuda("La contraseña distingue mayúsculas y minúsculas."), clave, cambiar),
                panel(new VerificacionEnDosPasos(mfa, yo.idUsuario())));
    }

    private static Div panel(com.vaadin.flow.component.Component... contenido) {
        Div d = new Div(contenido);
        d.addClassName("panel");
        return d;
    }
}
