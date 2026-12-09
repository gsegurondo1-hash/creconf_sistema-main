package com.creconf.backend.service;

import com.creconf.backend.dto.Asistencias;
import com.creconf.backend.seguridad.Roles;
import jakarta.annotation.security.RolesAllowed;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.util.List;

/**
 * Control de asistencia de empleados (V31, CU32). Solo el Administrador. La hora de entrada y de salida
 * las pone el sistema; un empleado tiene una sola asistencia por dia. Cada cambio queda en la bitacora.
 */
@RolesAllowed(Roles.ADMINISTRADOR)
public interface AsistenciaService {

    /** Marca la entrada de hoy. Falla si el empleado esta deshabilitado o ya marco entrada hoy. */
    Asistencias.Fila marcarEntrada(@NotNull Integer idEmpleado, String observacion, @NotNull Integer idUsuario);

    /** Marca la salida de una asistencia abierta. Falla si ya tiene salida. */
    Asistencias.Fila marcarSalida(@NotNull Integer idAsistencia, @NotNull Integer idUsuario);

    /** Asistencias del periodo; idEmpleado null = todos. */
    List<Asistencias.Fila> listar(@NotNull LocalDate desde, @NotNull LocalDate hasta, Integer idEmpleado);

    /** Horas trabajadas por empleado en el periodo. */
    List<Asistencias.Resumen> resumen(@NotNull LocalDate desde, @NotNull LocalDate hasta);
}
