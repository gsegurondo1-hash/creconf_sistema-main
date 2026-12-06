package com.creconf.backend.exception;

/** Se lanza cuando una operacion viola una regla de negocio (no un error tecnico). */
public class ReglaDeNegocioException extends RuntimeException {
    public ReglaDeNegocioException(String mensaje) {
        super(mensaje);
    }
}
