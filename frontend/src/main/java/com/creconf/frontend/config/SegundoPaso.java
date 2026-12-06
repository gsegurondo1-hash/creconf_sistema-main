package com.creconf.frontend.config;

import com.creconf.frontend.views.LoginView;
import com.creconf.frontend.views.VerificarCodigoView;
import com.vaadin.flow.router.BeforeEnterEvent;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * V28: mientras falta el codigo de la verificacion en dos pasos, cualquier pantalla (incluso las de
 * "cualquier usuario conectado", como el Inicio o Mi cuenta) lleva a /verificar-codigo.
 */
public final class SegundoPaso {

    private SegundoPaso() {
    }

    public static boolean faltaElCodigo() {
        return ExitoDeLogin.faltaElCodigo(SecurityContextHolder.getContext().getAuthentication());
    }

    static void exigir(BeforeEnterEvent evento) {
        Class<?> destino = evento.getNavigationTarget();
        if (faltaElCodigo() && destino != VerificarCodigoView.class && destino != LoginView.class) {
            evento.rerouteTo(VerificarCodigoView.class);
            return;
        }
        if (debeActivarla() && destino != com.creconf.frontend.views.cuenta.MiCuentaView.class && destino != LoginView.class) {
            evento.rerouteTo(com.creconf.frontend.views.cuenta.MiCuentaView.class);
            com.creconf.frontend.views.comunes.Ui.aviso("Para usar el sistema, el Administrador debe activar primero "
                    + "la verificación en dos pasos (abajo, en esta pantalla).");
        }
    }

    /** V29: el Administrador entro sin la verificacion y es obligatoria. */
    static boolean debeActivarla() {
        com.vaadin.flow.server.VaadinSession sesion = com.vaadin.flow.server.VaadinSession.getCurrent();
        return sesion != null && sesion.getSession() != null
                && Boolean.TRUE.equals(sesion.getSession().getAttribute(ExitoDeLogin.DEBE_ACTIVAR));
    }

    /** Ya la activo: deja de exigirlo en esta sesion. */
    public static void yaLaActivo() {
        com.vaadin.flow.server.VaadinSession sesion = com.vaadin.flow.server.VaadinSession.getCurrent();
        if (sesion != null && sesion.getSession() != null) {
            sesion.getSession().removeAttribute(ExitoDeLogin.DEBE_ACTIVAR);
        }
    }
}
