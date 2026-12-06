package com.creconf.backend.exception;

/** Se lanza cuando se busca por ID/clave y el registro no existe o esta deshabilitado. */
public class RecursoNoEncontradoException extends RuntimeException {
    public RecursoNoEncontradoException(String mensaje) {
        super(mensaje);
    }
}
