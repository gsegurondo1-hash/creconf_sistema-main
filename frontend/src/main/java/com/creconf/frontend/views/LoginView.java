package com.creconf.frontend.views;

import com.creconf.frontend.config.ManejadorFalloLogin;
import com.creconf.frontend.views.comunes.PantallaAcceso;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.login.LoginForm;
import com.vaadin.flow.component.login.LoginI18n;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.server.auth.AnonymousAllowed;

import java.util.List;
import java.util.Map;

/**
 * Inicio de sesion por correo (rama feature/login-seguro) con el diseño del Figma 2026: columna
 * centrada con el isotipo y el formulario (ver PantallaAcceso). El formulario es el LoginForm de
 * Vaadin, que envia a /login (Spring Security); los motivos de error llegan en la URL
 * (ManejadorFalloLogin). Su orden y sus iconos se ajustan en themes/creconf/components.
 */
@Route("login")
@PageTitle("Iniciar sesión | CRECONF")
@AnonymousAllowed
public class LoginView extends PantallaAcceso implements BeforeEnterObserver {

    static final String CREDENCIALES_INCORRECTAS = "Correo o contraseña incorrectos";
    static final String CUENTA_DESHABILITADA = "Tu cuenta está deshabilitada. Contacta al administrador.";

    private final LoginForm formulario = new LoginForm();
    private final LoginI18n i18n = LoginI18n.createDefault();

    public LoginView() {
        formulario.setAction("login");
        // El titulo va afuera (con la letra de los titulos); el LoginForm no repite el suyo.
        i18n.getForm().setTitle("");
        i18n.getForm().setUsername("Correo electrónico");
        i18n.getForm().setPassword("Contraseña");
        i18n.getForm().setSubmit("Ingresar");
        i18n.getForm().setForgotPassword("¿Olvidaste tu contraseña?");
        i18n.getErrorMessage().setTitle("No se pudo iniciar sesión");
        i18n.getErrorMessage().setMessage(CREDENCIALES_INCORRECTAS);
        i18n.getErrorMessage().setUsername("El correo electrónico es obligatorio.");
        i18n.getErrorMessage().setPassword("La contraseña es obligatoria.");
        formulario.setI18n(i18n);
        formulario.setForgotPasswordButtonVisible(true);
        formulario.addForgotPasswordListener(e -> getUI().ifPresent(ui -> ui.navigate(RecuperarContrasenaView.class)));
        formulario.addClassName("formulario-login");

        H1 titulo = new H1("Iniciar sesión");
        titulo.addClassName("titulo-acceso");

        tarjeta().add(titulo, formulario);
        // Iconos de correo y candado al inicio de los campos (Figma). El LoginForm no los ofrece en
        // Java; sus campos estan en la pagina (sin shadow DOM) y aceptan un icono en el slot "prefix".
        formulario.getElement().executeJs("""
                const poner = (id, icono) => {
                  const campo = this.querySelector('#' + id);
                  if (!campo || campo.querySelector('[slot=prefix]')) return;
                  const i = document.createElement('vaadin-icon');
                  i.setAttribute('icon', icono);
                  i.setAttribute('slot', 'prefix');
                  campo.appendChild(i);
                };
                poner('vaadinLoginUsername', 'vaadin:envelope-o');
                poner('vaadinLoginPassword', 'vaadin:lock');
                """);
    }

    /** Spring Security vuelve a /login?error (con el motivo, ver ManejadorFalloLogin) cuando el login falla. */
    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        Map<String, List<String>> parametros = event.getLocation().getQueryParameters().getParameters();
        if (!parametros.containsKey("error")) {
            formulario.setError(false);
            return;
        }
        String motivo = parametros.get("error").stream().findFirst().orElse("");
        i18n.getErrorMessage().setMessage(switch (motivo) {
            case ManejadorFalloLogin.BLOQUEADA -> mensajeBloqueo(parametros.get(ManejadorFalloLogin.MINUTOS));
            case ManejadorFalloLogin.DESHABILITADA -> CUENTA_DESHABILITADA;
            case ManejadorFalloLogin.SESION_CERRADA -> "Tu sesión se cerró porque cambiaron tus datos de acceso "
                    + "(contraseña, rol o estado de la cuenta). Vuelve a iniciar sesión.";
            case ManejadorFalloLogin.DEMASIADOS -> "Demasiados intentos de inicio de sesión desde esta conexión. "
                    + "Espera unos minutos e inténtalo de nuevo.";
            default -> CREDENCIALES_INCORRECTAS;
        });
        formulario.setI18n(i18n);
        formulario.setError(true);
    }

    static String mensajeBloqueo(List<String> minutosEnUrl) {
        int minutos = 1;
        if (minutosEnUrl != null && !minutosEnUrl.isEmpty() && minutosEnUrl.get(0).matches("\\d{1,5}")) {
            minutos = Math.max(1, Integer.parseInt(minutosEnUrl.get(0)));
        }
        return "Demasiados intentos fallidos. Intenta de nuevo en " + minutos
                + (minutos == 1 ? " minuto" : " minutos") + " o recupera tu contraseña.";
    }
}
