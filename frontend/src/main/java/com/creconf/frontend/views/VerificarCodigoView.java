package com.creconf.frontend.views;

import com.creconf.backend.seguridad.CuentaCreconf;
import com.creconf.backend.service.MfaService;
import com.creconf.frontend.config.SegundoPaso;
import com.creconf.frontend.seguridad.UsuarioActual;
import com.creconf.frontend.views.comunes.PantallaAcceso;
import com.creconf.frontend.views.comunes.Ui;
import com.vaadin.flow.component.Key;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.server.VaadinServletRequest;
import com.vaadin.flow.server.VaadinServletResponse;
import jakarta.annotation.security.PermitAll;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;

/**
 * V28: segundo paso del inicio de sesion (solo para quien activo la verificacion en dos pasos). Con el
 * codigo correcto la sesion recibe su rol; cada codigo equivocado cuenta como intento fallido (el mismo
 * bloqueo de 5 intentos del inicio de sesion).
 */
@Route(VerificarCodigoView.RUTA)
@PageTitle("Verificación en dos pasos | CRECONF")
@PermitAll
public class VerificarCodigoView extends PantallaAcceso implements BeforeEnterObserver {

    public static final String RUTA = "verificar-codigo";

    public VerificarCodigoView(MfaService mfa, UsuarioActual usuario) {
        TextField codigo = new TextField("Código de 6 dígitos");
        codigo.setWidthFull();
        codigo.setMaxLength(6);
        codigo.setAllowedCharPattern("[0-9]");
        codigo.setAutofocus(true);
        codigo.getElement().setAttribute("inputmode", "numeric");
        codigo.getElement().setAttribute("autocomplete", "one-time-code");

        Button verificar = Ui.primario("Verificar", VaadinIcon.CHECK, e -> {
            CuentaCreconf cuenta = usuario.cuenta();
            if (!mfa.verificarAlEntrar(cuenta.getIdUsuario(), codigo.getValue())) {
                codigo.clear();
                codigo.setInvalid(true);
                codigo.setErrorMessage("Código incorrecto o vencido: escribe el que muestra ahora la app. "
                        + "Tras 5 errores la cuenta se bloquea 15 minutos.");
                return;
            }
            completarSesion(cuenta);
            // Recarga completa en el Inicio, ya con el rol (menu y permisos). Siempre a la raiz: si la URL era
            // otra pantalla (la persona escribio /clientes antes del codigo), un "" no recargaria nada.
            UI.getCurrent().getPage().setLocation(VaadinServletRequest.getCurrent().getContextPath() + "/");
        });
        verificar.setWidthFull();
        verificar.addClickShortcut(Key.ENTER);
        Button salir = new Button("Salir", e -> usuario.cerrarSesion());
        salir.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        salir.setWidthFull();

        Div formulario = new Div(new H3("Verificación en dos pasos"),
                Ui.ayuda("Abre la app de verificación de tu celular y escribe el código de 6 dígitos de CRECONF."),
                codigo, verificar, salir);
        formulario.addClassName("contenido-acceso");
        tarjeta().add(formulario);
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        // Si ya paso el segundo paso (o nunca lo necesito), no tiene nada que hacer aqui.
        if (!SegundoPaso.faltaElCodigo()) {
            event.forwardTo("");
        }
    }

    /** La sesion pasa de "falta el codigo" al rol de la persona. */
    private static void completarSesion(CuentaCreconf cuenta) {
        SecurityContext contexto = SecurityContextHolder.createEmptyContext();
        contexto.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(cuenta, null, cuenta.getAuthorities()));
        SecurityContextHolder.setContext(contexto);
        new HttpSessionSecurityContextRepository().saveContext(contexto,
                VaadinServletRequest.getCurrent().getHttpServletRequest(),
                VaadinServletResponse.getCurrent().getHttpServletResponse());
    }
}
