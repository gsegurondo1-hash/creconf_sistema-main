package com.creconf.frontend.seguridad;

import com.creconf.backend.exception.ReglaDeNegocioException;
import com.creconf.backend.seguridad.CuentaCreconf;
import com.creconf.backend.seguridad.Roles;
import com.vaadin.flow.spring.security.AuthenticationContext;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * La persona conectada. Las pantallas toman de aqui el idUsuario / idEmpleado
 * que piden los servicios (compras, movimientos, despachos...): nunca de un
 * campo que el usuario escriba.
 */
@Component
public class UsuarioActual {

    private final AuthenticationContext autenticacion;

    public UsuarioActual(AuthenticationContext autenticacion) {
        this.autenticacion = autenticacion;
    }

    /** Vacio si no hay sesion (o si es de una version anterior de la app). */
    public Optional<CuentaCreconf> cuentaOpcional() {
        return autenticacion.getAuthenticatedUser(CuentaCreconf.class);
    }

    public CuentaCreconf cuenta() {
        return cuentaOpcional().orElseThrow(() -> new IllegalStateException("No hay un usuario conectado"));
    }

    public Integer idUsuario() {
        return cuenta().getIdUsuario();
    }

    /** Para servicios que piden el empleado (asesor, responsable de etapa...). */
    public Integer idEmpleado() {
        Integer id = cuenta().getIdEmpleado();
        if (id == null) {
            throw new ReglaDeNegocioException("Tu cuenta no está registrada como empleado");
        }
        return id;
    }

    public String nombre() {
        return cuenta().getNombre();
    }

    public String nombreRol() {
        return cuenta().getNombreRol();
    }

    public boolean tieneRol(String rol) {
        return cuentaOpcional().map(c -> c.tieneRol(rol)).orElse(false);
    }

    public boolean esAdministrador() {
        return tieneRol(Roles.ADMINISTRADOR);
    }

    public void cerrarSesion() {
        autenticacion.logout();
    }
}
