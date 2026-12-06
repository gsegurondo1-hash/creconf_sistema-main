package com.creconf.backend.service;

import jakarta.annotation.security.RolesAllowed;
import com.creconf.backend.seguridad.Roles;
import com.creconf.backend.dto.Mfa;
import jakarta.validation.constraints.NotNull;

/**
 * V28: verificacion en dos pasos (despues de la contraseña, un codigo de 6 digitos de una app del
 * celular). Cada persona la activa desde Mi cuenta; si pierde el celular, el Administrador se la quita.
 * Los codigos equivocados cuentan como intentos fallidos de inicio de sesion (mismo bloqueo).
 */
public interface MfaService {

    /** false si el servidor no tiene la clave de cifrado (MFA_CLAVE): no se puede activar. */
    boolean disponible();

    boolean activa(@NotNull Integer idUsuario);

    /** Prepara la activacion: genera el secreto (aun sin activar) y devuelve lo que se muestra en pantalla. */
    Mfa.Activacion iniciarActivacion(@NotNull Integer idUsuario);

    /** Activa con el primer codigo de la app (prueba que quedo bien configurada). */
    void activar(@NotNull Integer idUsuario, String codigo);

    /** La propia persona la apaga, con un codigo valido. */
    void desactivar(@NotNull Integer idUsuario, String codigo);

    /** El Administrador se la quita a otra persona (perdio el celular). */
    @RolesAllowed({Roles.ADMINISTRADOR})
    void quitar(@NotNull Integer idAdmin, @NotNull Integer idUsuario);

    /** Segundo paso del inicio de sesion. false = codigo incorrecto (cuenta como intento fallido). */
    boolean verificarAlEntrar(@NotNull Integer idUsuario, String codigo);
}
