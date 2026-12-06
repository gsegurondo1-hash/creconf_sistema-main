package com.creconf.backend.service.impl;

import com.creconf.backend.entity.Empleado;
import com.creconf.backend.exception.RecursoNoEncontradoException;
import com.creconf.backend.exception.ReglaDeNegocioException;
import com.creconf.backend.repository.EmpleadoRepository;
import org.springframework.util.StringUtils;

import java.util.Set;

/** Validaciones que comparten varios servicios. */
final class ReglasComunes {

    private ReglasComunes() {
    }

    /** Empleado existente, habilitado y de alguna de las areas indicadas. */
    static Empleado empleadoActivoDeArea(EmpleadoRepository repo, Integer idEmpleado, Set<String> areas, String rol) {
        Empleado e = repo.findById(idEmpleado)
                .orElseThrow(() -> new RecursoNoEncontradoException("Empleado no encontrado: " + idEmpleado));
        if (!Boolean.TRUE.equals(e.getHabilitado())) {
            throw new ReglaDeNegocioException("El empleado " + nombre(e) + " esta deshabilitado");
        }
        if (!areas.contains(e.getAreaResponsable())) {
            throw new ReglaDeNegocioException(nombre(e) + " es del area '" + e.getAreaResponsable()
                    + "' y no puede ser " + rol);
        }
        return e;
    }

    static String nombre(Empleado e) {
        return e.getUsuario() != null ? e.getUsuario().getNombre() : "#" + e.getIdEmpleado();
    }

    static String limpiar(String valor) {
        return StringUtils.hasText(valor) ? valor.trim() : null;
    }
}
