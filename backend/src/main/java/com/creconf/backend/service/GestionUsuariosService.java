package com.creconf.backend.service;

import jakarta.annotation.security.RolesAllowed;
import com.creconf.backend.seguridad.Roles;
import com.creconf.backend.dto.GestionUsuarios.Eliminacion;
import com.creconf.backend.dto.GestionUsuarios.Fila;
import com.creconf.backend.dto.GestionUsuarios.NuevoUsuario;
import com.creconf.backend.dto.GestionUsuarios.RolAsignable;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * Administracion de usuarios: solo el Administrador gestiona correos y
 * roles. Cada operacion recibe idAdmin (quien la hace, tomado de la sesion)
 * y lo verifica; todo cambio queda en la bitacora.
 *
 * Protecciones: el administrador no puede deshabilitarse, eliminarse ni
 * quitarse el rol a si mismo, y siempre debe quedar al menos un
 * Administrador activo.
 */
@RolesAllowed({Roles.ADMINISTRADOR})
public interface GestionUsuariosService {

    /** Todas las cuentas; con busqueda, las que la contienen en el correo o el nombre (sin distinguir mayusculas). */
    List<Fila> listar(String busqueda);

    /** Roles que se pueden asignar: todos menos Cliente, con su area. */
    List<RolAsignable> rolesAsignables();

    /**
     * Crea el usuario y su empleado (area segun el rol) y le envia la
     * invitacion para crear su contraseña. Si el correo ya existe lanza
     * DuplicadoException; si la invitacion no se puede enviar, no se crea nada.
     */
    Fila crear(@Valid @NotNull NuevoUsuario nuevo, @NotNull Integer idAdmin);

    /** Cambia el rol y, con el, el area del empleado. */
    Fila cambiarRol(@NotNull Integer idUsuario, @NotNull Integer idRol, @NotNull Integer idAdmin);

    /** Quita el bloqueo por intentos fallidos y pone el contador en 0. */
    Fila desbloquear(@NotNull Integer idUsuario, @NotNull Integer idAdmin);

    /** Envia de nuevo el enlace para crear la contraseña (los anteriores dejan de servir). */
    void reenviarEnlace(@NotNull Integer idUsuario, @NotNull Integer idAdmin);

    Fila deshabilitar(@NotNull Integer idUsuario, @NotNull Integer idAdmin);

    Fila habilitar(@NotNull Integer idUsuario, @NotNull Integer idAdmin);

    /**
     * Si el usuario tiene historial (pedidos, cotizaciones, diseños, etapas,
     * reposiciones, compras, movimientos, despachos o acciones en la bitacora)
     * se DESHABILITA en vez de borrarlo; si no tiene, se borra.
     */
    Eliminacion eliminar(@NotNull Integer idUsuario, @NotNull Integer idAdmin);
}
