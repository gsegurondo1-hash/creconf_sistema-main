package com.creconf.backend.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;

/** Datos de la pantalla "Usuarios" (Administracion). */
public final class GestionUsuarios {

    private GestionUsuarios() {
    }

    /** Estado de una cuenta, tal como lo ve el administrador. */
    public enum EstadoCuenta {
        ACTIVO("Activo"),
        DESHABILITADO("Deshabilitado"),
        BLOQUEADO("Bloqueado");

        private final String etiqueta;

        EstadoCuenta(String etiqueta) {
            this.etiqueta = etiqueta;
        }

        public String getEtiqueta() {
            return etiqueta;
        }
    }

    /**
     * Alta de usuario. No lleva contraseña: el sistema envia al correo una
     * invitacion para que la persona la cree. El area sale del rol.
     */
    public record NuevoUsuario(
            @NotBlank(message = "El correo es obligatorio")
            @Email(message = "Escribe un correo válido")
            @Size(max = 100) String correo,
            @NotBlank(message = "El nombre es obligatorio") @Size(max = 150) String nombre,
            @NotNull(message = "Elige un rol") Integer idRol
    ) {
    }

    /** Una fila de la lista. bloqueadoHasta solo viene cuando el estado es BLOQUEADO. */
    public record Fila(
            Integer idUsuario,
            String correo,
            String nombre,
            Integer idRol,
            String rol,
            String area,
            EstadoCuenta estado,
            OffsetDateTime bloqueadoHasta,
            OffsetDateTime ultimoAcceso,
            /* V28 */
            boolean verificacionEnDosPasos
    ) {
    }

    /** Rol que se le puede dar a un usuario (todos menos Cliente), con el area que le corresponde. */
    public record RolAsignable(Integer idRol, String nombre, String area) {
    }

    /**
     * Resultado de "Eliminar": eliminado = true si se borro; false si tenia
     * historial y solo se deshabilito. El mensaje explica cual de las dos y por que.
     */
    public record Eliminacion(boolean eliminado, String mensaje) {
    }
}
