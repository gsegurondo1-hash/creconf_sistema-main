package com.creconf.backend.service;

import jakarta.annotation.security.RolesAllowed;
import com.creconf.backend.seguridad.Roles;
import com.creconf.backend.dto.UsuarioResponse;
import com.creconf.backend.entity.TemaVisual;
import com.creconf.backend.entity.Usuario;

import java.util.List;

/**
 * Operaciones de bajo nivel sobre Usuario. La creacion de un Usuario
 * "de negocio" (con Cliente o Empleado asociado) vive en
 * ClienteService/EmpleadoService, que usan este service por dentro.
 */
public interface UsuarioService {

    /** Crea el Usuario base con la contrasena ya hasheada (BCrypt). El username es
     *  obligatorio, se guarda en minusculas y es unico sin distinguir mayusculas.
     *  Lanza DuplicadoException si el username o el email ya existen. */
    Usuario crear(Integer idRol, String username, String nombre, String telefono, String email,
                   String passwordPlano, String direccion);

    UsuarioResponse buscarPorId(Integer idUsuario);

    Usuario buscarEntidadPorEmail(String email);

    /** Sin distinguir mayusculas ("Admin" = "admin"). */
    Usuario buscarEntidadPorUsername(String username);

    void cambiarPassword(Integer idUsuario, String passwordActual, String passwordNuevo);

    /** Todas las cuentas (habilitadas o no), por id. */
    List<UsuarioResponse> listar();

    /** El administrador pone una contraseña nueva (minimo 8 caracteres) sin conocer la anterior. */
    @RolesAllowed({Roles.ADMINISTRADOR})
    void restablecerPassword(Integer idUsuario, String passwordNuevo);

    /** "Mi perfil": el propio usuario actualiza sus datos de contacto (el correo y el usuario no cambian). */
    UsuarioResponse actualizarPerfil(Integer idUsuario, String nombre, String telefono, String direccion);

    /** Tema de la interfaz que eligio el usuario (claro por defecto). */
    TemaVisual temaPreferido(Integer idUsuario);

    /** Guarda el tema elegido con el boton sol/luna; vale desde cualquier equipo. No va a la bitacora. */
    void cambiarTema(Integer idUsuario, TemaVisual tema);

    @RolesAllowed({Roles.ADMINISTRADOR})
    void habilitar(Integer idUsuario);

    @RolesAllowed({Roles.ADMINISTRADOR})
    void deshabilitar(Integer idUsuario);
}
