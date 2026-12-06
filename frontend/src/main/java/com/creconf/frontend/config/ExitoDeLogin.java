package com.creconf.frontend.config;

import com.creconf.backend.seguridad.CuentaCreconf;
import com.creconf.backend.service.MfaService;
import com.creconf.frontend.views.VerificarCodigoView;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;

import java.io.IOException;
import java.util.List;

/**
 * V28: despues de la contraseña correcta. Si la persona tiene activa la verificacion en dos pasos,
 * su sesion queda con un unico permiso "MFA_PENDIENTE" (ningun rol: no abre ninguna pantalla) y va a
 * /verificar-codigo; recien con el codigo correcto recibe su rol. Si no la tiene, sigue como siempre.
 */
class ExitoDeLogin implements AuthenticationSuccessHandler {

    /** Unico permiso mientras falta el codigo de la app. */
    static final String MFA_PENDIENTE = "MFA_PENDIENTE";

    /** V29: atributo de sesion mientras el Administrador debe activar la verificacion (si es obligatoria). */
    static final String DEBE_ACTIVAR = "creconf.mfa.debeActivar";

    private final MfaService mfa;
    private final AuthenticationSuccessHandler normal;
    private final boolean obligatoriaParaAdmin;

    ExitoDeLogin(MfaService mfa, AuthenticationSuccessHandler normal, boolean obligatoriaParaAdmin) {
        this.mfa = mfa;
        this.normal = normal;
        this.obligatoriaParaAdmin = obligatoriaParaAdmin;
    }

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
                                        Authentication authentication) throws IOException, ServletException {
        if (authentication.getPrincipal() instanceof CuentaCreconf cuenta && mfa.activa(cuenta.getIdUsuario())) {
            SecurityContext contexto = SecurityContextHolder.createEmptyContext();
            contexto.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(cuenta, null,
                    List.of(new SimpleGrantedAuthority(MFA_PENDIENTE))));
            SecurityContextHolder.setContext(contexto);
            new HttpSessionSecurityContextRepository().saveContext(contexto, request, response);
            response.sendRedirect(request.getContextPath() + "/" + VerificarCodigoView.RUTA);
            return;
        }
        if (obligatoriaParaAdmin && authentication.getPrincipal() instanceof CuentaCreconf cuenta
                && cuenta.tieneRol(com.creconf.backend.seguridad.Roles.ADMINISTRADOR) && mfa.disponible()) {
            // V29: entra, pero solo puede usar Mi cuenta hasta activar la verificacion (ver SegundoPaso)
            request.getSession().setAttribute(DEBE_ACTIVAR, Boolean.TRUE);
        }
        normal.onAuthenticationSuccess(request, response, authentication);
    }

    /** true si la sesion ya paso la contraseña pero falta el codigo de la app. */
    static boolean faltaElCodigo(Authentication a) {
        return a != null && a.getAuthorities().stream().anyMatch(g -> MFA_PENDIENTE.equals(g.getAuthority()));
    }
}
