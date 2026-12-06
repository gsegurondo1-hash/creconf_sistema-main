package com.creconf.frontend.views.cuenta;

import com.creconf.backend.dto.Mfa;
import com.creconf.backend.service.MfaService;
import com.creconf.frontend.views.comunes.CodigoQr;
import com.creconf.frontend.views.comunes.Ui;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.TextField;

/**
 * V28 (Mi cuenta): activar o desactivar la verificacion en dos pasos. Al activarla se muestra un codigo
 * QR para la app del celular (Google Authenticator, Microsoft Authenticator…) y se pide el primer
 * codigo, asi se comprueba que quedo bien configurada.
 */
class VerificacionEnDosPasos extends VerticalLayout {

    private final MfaService mfa;
    private final Integer idUsuario;

    VerificacionEnDosPasos(MfaService mfa, Integer idUsuario) {
        this.mfa = mfa;
        this.idUsuario = idUsuario;
        setPadding(false);
        dibujar();
    }

    private void dibujar() {
        removeAll();
        add(new H3("Verificación en dos pasos"));
        if (!mfa.disponible()) {
            add(Ui.ayuda("No está disponible en este servidor todavía (falta configurar la clave MFA_CLAVE). "
                    + "Avísale al Administrador."));
            return;
        }
        if (mfa.activa(idUsuario)) {
            TextField codigo = campoCodigo();
            add(Ui.etiqueta("Activa", Ui.Tono.EXITO),
                    Ui.ayuda("Al iniciar sesión, después de la contraseña, se te pide el código de la app del celular. "
                            + "Si cambias de celular, desactívala aquí antes (o pídele al Administrador que la quite)."),
                    codigo,
                    Ui.secundario("Desactivar", VaadinIcon.CLOSE_CIRCLE, e -> {
                        mfa.desactivar(idUsuario, codigo.getValue());
                        Ui.exito("Verificación en dos pasos desactivada");
                        dibujar();
                    }));
            return;
        }
        add(Ui.ayuda("Además de tu contraseña, al entrar se te pedirá un código de 6 dígitos que muestra una app del "
                        + "celular (Google Authenticator, Microsoft Authenticator…). Así, aunque alguien sepa tu "
                        + "contraseña, no puede entrar. Muy recomendada para el Administrador."),
                Ui.primario("Activar", VaadinIcon.MOBILE, e -> activar()));
    }

    private void activar() {
        Mfa.Activacion a = mfa.iniciarActivacion(idUsuario);
        Span clave = new Span(a.secreto());
        clave.addClassName("clave-mfa");
        TextField codigo = campoCodigo();
        VerticalLayout contenido = new VerticalLayout(
                Ui.ayuda("1. Instala en tu celular Google Authenticator o Microsoft Authenticator. "
                        + "2. En la app toca «+» y escanea este código. 3. Escribe el código de 6 dígitos que aparece."),
                CodigoQr.imagen(a.uri(), "Código QR para la app de verificación"),
                Ui.dato("Si no puedes escanear, escribe esta clave en la app", clave),
                codigo);
        contenido.setPadding(false);
        Ui.dialogo("Activar verificación en dos pasos", contenido, "Activar", () -> {
            mfa.activar(idUsuario, codigo.getValue());
            com.creconf.frontend.config.SegundoPaso.yaLaActivo();
            Ui.exito("Verificación en dos pasos activada. La próxima vez que entres te pedirá el código.");
            dibujar();
        });
    }

    private static TextField campoCodigo() {
        TextField codigo = new TextField("Código de 6 dígitos de la app");
        codigo.setMaxLength(6);
        codigo.setAllowedCharPattern("[0-9]");
        codigo.addClassName("campo-medio");
        codigo.getElement().setAttribute("inputmode", "numeric");
        codigo.getElement().setAttribute("autocomplete", "one-time-code");
        return codigo;
    }
}
