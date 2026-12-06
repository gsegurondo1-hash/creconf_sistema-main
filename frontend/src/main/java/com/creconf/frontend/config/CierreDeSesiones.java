package com.creconf.frontend.config;

import com.creconf.backend.seguridad.CuentaCambiada;
import com.creconf.backend.seguridad.CuentaCreconf;
import com.vaadin.flow.server.VaadinRequest;
import com.vaadin.flow.server.WrappedSession;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.session.SessionInformation;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.web.session.SessionInformationExpiredEvent;
import org.springframework.security.web.session.SessionInformationExpiredStrategy;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * V29: cuando a una cuenta le cambian el rol, la deshabilitan, cambia su contraseña o le quitan la
 * verificacion en dos pasos, sus sesiones abiertas se cierran AL INSTANTE (antes seguian hasta 30 min
 * sin uso). Se mantiene solo la sesion de quien hizo el cambio si es la misma persona (cambio su propia
 * contraseña desde Mi cuenta). Se ejecuta despues del commit: si la operacion falla, no se cierra nada.
 */
@Component
public class CierreDeSesiones {

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(CierreDeSesiones.class);

    /**
     * Respuesta para una llamada interna de Vaadin (latido, clic) de una sesion cerrada: el cliente de Vaadin
     * lleva el navegador a esa direccion (el inicio de sesion con el aviso de por que se cerro).
     */
    static String respuestaVaadin(String contexto) {
        return "for(;;);[{\"meta\":{\"redirect\":{\"url\":\"" + contexto + "/login?error="
                + ManejadorFalloLogin.SESION_CERRADA + "\"}}}]";
    }

    private final SessionRegistry registro;

    public CierreDeSesiones(SessionRegistry registro) {
        this.registro = registro;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void alCambiarLaCuenta(CuentaCambiada cambio) {
        int cerradas = cerrar(cambio.idUsuario(), sesionActual());
        if (cerradas > 0) {
            log.info("Se cerraron {} sesion(es) del usuario {}: {}", cerradas, cambio.idUsuario(), cambio.motivo());
        }
    }

    /** Expira las sesiones de esa cuenta salvo la indicada (puede ser null). Devuelve cuantas cerro. */
    int cerrar(Integer idUsuario, String salvoSesion) {
        int cerradas = 0;
        for (Object principal : registro.getAllPrincipals()) {
            if (principal instanceof CuentaCreconf cuenta && idUsuario.equals(cuenta.getIdUsuario())) {
                for (SessionInformation s : registro.getAllSessions(principal, false)) {
                    if (!s.getSessionId().equals(salvoSesion)) {
                        s.expireNow();
                        cerradas++;
                    }
                }
            }
        }
        return cerradas;
    }

    private static String sesionActual() {
        VaadinRequest request = VaadinRequest.getCurrent();
        WrappedSession sesion = request == null ? null : request.getWrappedSession(false);
        return sesion == null ? null : sesion.getId();
    }

    /**
     * Que hacer en la siguiente peticion de una sesion cerrada: si es una llamada interna de Vaadin, la
     * respuesta de "sesion vencida" (el navegador recarga); si es una pagina, al inicio de sesion con aviso.
     */
    static SessionInformationExpiredStrategy alVencer() {
        return (SessionInformationExpiredEvent evento) -> {
            HttpServletRequest request = evento.getRequest();
            HttpServletResponse response = evento.getResponse();
            if (request.getParameter("v-r") != null) {
                response.setContentType("application/json; charset=UTF-8");
                response.getOutputStream().write(respuestaVaadin(request.getContextPath()).getBytes(StandardCharsets.UTF_8));
                return;
            }
            redirigir(request, response);
        };
    }

    private static void redirigir(HttpServletRequest request, HttpServletResponse response) throws IOException {
        response.sendRedirect(request.getContextPath() + "/login?error=" + ManejadorFalloLogin.SESION_CERRADA);
    }
}
