package com.creconf.backend.service;

import jakarta.annotation.security.RolesAllowed;
import com.creconf.backend.seguridad.Roles;
import jakarta.validation.Valid;
import com.creconf.backend.dto.EmpleadoRequest;
import com.creconf.backend.dto.EmpleadoResponse;
import java.util.List;

public interface EmpleadoService {

    /** Crea Usuario + Empleado en una sola transaccion. */
    @RolesAllowed({Roles.ADMINISTRADOR})
    EmpleadoResponse registrar(@Valid EmpleadoRequest request);

    EmpleadoResponse buscarPorId(Integer idEmpleado);

    List<EmpleadoResponse> listarPorArea(String areaResponsable);

    List<EmpleadoResponse> listarTodos();

    @RolesAllowed({Roles.ADMINISTRADOR})
    void deshabilitar(Integer idEmpleado);

    @RolesAllowed({Roles.ADMINISTRADOR})
    void habilitar(Integer idEmpleado);
}
