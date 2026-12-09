package com.creconf.backend.repository;

import com.creconf.backend.entity.Asistencia;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface AsistenciaRepository extends JpaRepository<Asistencia, Integer> {

    boolean existsByEmpleado_IdEmpleadoAndFecha(Integer idEmpleado, LocalDate fecha);

    /** Asistencias del periodo (y de un empleado si se indica), las mas recientes primero. */
    @EntityGraph(attributePaths = {"empleado", "empleado.usuario"})
    @Query("""
            SELECT a FROM Asistencia a
            WHERE a.fecha BETWEEN :desde AND :hasta
              AND (:idEmpleado IS NULL OR a.empleado.idEmpleado = :idEmpleado)
            ORDER BY a.fecha DESC, a.horaEntrada DESC
            """)
    List<Asistencia> delPeriodo(@Param("desde") LocalDate desde, @Param("hasta") LocalDate hasta,
                                @Param("idEmpleado") Integer idEmpleado);
}
