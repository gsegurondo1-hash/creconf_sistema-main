package com.creconf.frontend.config;

import com.creconf.backend.service.AccesoService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * Cuando el login falla, vuelve a /login diciendo POR QUE, para que
 * LoginView muestre el mensaje correcto: credenciales incorrectas
 * (?error), cuenta bloqueada (?error=bloqueada&minutos=N) o cuenta
 * deshabilitada (?error=deshabilitada).
 */
@Component
public class ManejadorFalloLogin implements AuthenticationFailureHandler {

    public static final String BLOQUEADA = "bloqueada";
    public static final String DESHABILITADA = "deshabilitada";
    public static final String MINUTOS = "minutos";
    /** V29: la sesion se cerro porque cambiaron los datos de acceso de la cuenta. */
    public static final String SESION_CERRADA = "sesion";
    /** V29: demasiados intentos desde la misma direccion IP. */
    public static final String DEMASIADOS = "demasiados";

    private final AccesoService accesoService;

    public ManejadorFalloLogin(AccesoService accesoService) {
        this.accesoService = accesoService;
    }

    @Override
    public void onAuthenticationFailure(HttpServletRequest request, HttpServletResponse response,
                                        AuthenticationException exception) throws IOException {
        String destino = request.getContextPath() + "/login?error";
        if (exception instanceof LockedException) {
            long minutos = Math.max(1, accesoService.minutosDeBloqueoRestantes(request.getParameter("username")));
            destino += "=" + BLOQUEADA + "&" + MINUTOS + "=" + minutos;
        } else if (exception instanceof DisabledException) {
            destino += "=" + DESHABILITADA;
        }
        response.sendRedirect(destino);
    }
}
