package com.creconf.backend.seguridad;

import lombok.Getter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.User;

import java.util.Collection;

/**
 * La persona conectada: ademas de usuario/contraseña/rol (lo que pide Spring
 * Security) guarda su id, su nombre para mostrar y su empleado, para que las
 * pantallas no tengan que pedirle al usuario que escriba su propio id.
 */
@Getter
public class CuentaCreconf extends User {

    private final Integer idUsuario;
    /** null si la cuenta no es de un empleado. */
    private final Integer idEmpleado;
    private final String nombre;
    /** Nombre del rol tal como esta en BD ("Diseñador"). */
    private final String nombreRol;

    public CuentaCreconf(Integer idUsuario, Integer idEmpleado, String username, String password,
                         String nombre, String nombreRol, boolean habilitada, boolean bloqueada,
                         Collection<? extends GrantedAuthority> autoridades) {
        super(username, password, habilitada, true, true, !bloqueada, autoridades);
        this.idUsuario = idUsuario;
        this.idEmpleado = idEmpleado;
        this.nombre = nombre;
        this.nombreRol = nombreRol;
    }

    public boolean tieneRol(String rol) {
        return getAuthorities().stream().anyMatch(a -> a.getAuthority().equals(Roles.autoridad(rol)));
    }
}
