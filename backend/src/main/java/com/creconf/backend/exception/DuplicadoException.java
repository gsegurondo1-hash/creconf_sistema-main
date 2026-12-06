package com.creconf.backend.exception;

/** Se lanza al violar una unicidad de negocio (email, documento, SKU, etc.). */
public class DuplicadoException extends RuntimeException {
    public DuplicadoException(String mensaje) {
        super(mensaje);
    }
}
