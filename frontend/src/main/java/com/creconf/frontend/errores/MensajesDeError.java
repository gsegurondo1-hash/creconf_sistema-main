package com.creconf.frontend.errores;

import com.creconf.backend.exception.DuplicadoException;
import com.creconf.backend.exception.RecursoNoEncontradoException;
import com.creconf.backend.exception.ReglaDeNegocioException;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Path;
import org.springframework.security.access.AccessDeniedException;

import java.sql.SQLException;
import java.util.Comparator;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Traduce una excepcion a un mensaje claro en español para el usuario.
 * Recorre toda la cadena de causas: Vaadin y Spring suelen envolver la
 * excepcion original.
 */
public final class MensajesDeError {

    public static final String INESPERADO =
            "Ocurrió un error inesperado. Intenta de nuevo y, si se repite, avisa al administrador.";

    /** SQLSTATE de RAISE EXCEPTION en los triggers y procedimientos de la BD. */
    private static final String SQLSTATE_REGLA_BD = "P0001";

    private MensajesDeError() {
    }

    /** Mensaje para el usuario si es un error esperado (de negocio o validacion); vacio si es un fallo. */
    public static Optional<String> deNegocio(Throwable error) {
        for (Throwable t = error; t != null; t = t.getCause() == t ? null : t.getCause()) {
            if (t instanceof ReglaDeNegocioException
                    || t instanceof DuplicadoException
                    || t instanceof RecursoNoEncontradoException) {
                return Optional.ofNullable(t.getMessage());
            }
            if (t instanceof ConstraintViolationException cve) {
                return Optional.of(validaciones(cve));
            }
            if (t instanceof AccessDeniedException) {
                return Optional.of("No tienes permiso para hacer esta acción.");
            }
            if (t instanceof SQLException sql && SQLSTATE_REGLA_BD.equals(sql.getSQLState())) {
                return Optional.of(mensajeDeLaBd(sql.getMessage()));
            }
        }
        return Optional.empty();
    }

    public static String para(Throwable error) {
        return deNegocio(error).orElse(INESPERADO);
    }

    private static String validaciones(ConstraintViolationException cve) {
        if (cve.getConstraintViolations() == null || cve.getConstraintViolations().isEmpty()) {
            return "Revisa los datos ingresados.";
        }
        return "Revisa los datos: " + cve.getConstraintViolations().stream()
                .sorted(Comparator.comparing(v -> v.getPropertyPath().toString()))
                .map(v -> campo(v) + " " + v.getMessage())
                .distinct()
                .collect(Collectors.joining("; "));
    }

    /** Ultimo tramo de la ruta: "registrar.request.nroDocumento" -> "nroDocumento". */
    private static String campo(ConstraintViolation<?> v) {
        String ultimo = "";
        for (Path.Node nodo : v.getPropertyPath()) {
            if (nodo.getName() != null) {
                ultimo = nodo.getName();
            }
        }
        return ultimo;
    }

    /** "ERROR: No hay stock\n  Where: PL/pgSQL..." -> "No hay stock". */
    private static String mensajeDeLaBd(String mensaje) {
        if (mensaje == null) {
            return INESPERADO;
        }
        String primeraLinea = mensaje.lines().findFirst().orElse(mensaje).trim();
        return primeraLinea.startsWith("ERROR:") ? primeraLinea.substring("ERROR:".length()).trim() : primeraLinea;
    }
}
