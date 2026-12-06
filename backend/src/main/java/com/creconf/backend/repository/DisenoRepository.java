package com.creconf.backend.repository;

import com.creconf.backend.entity.Diseno;
import com.creconf.backend.entity.EstadoDiseno;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface DisenoRepository extends JpaRepository<Diseno, Integer> {

    @EntityGraph(attributePaths = {"pedido", "pedido.cliente", "disenador", "disenador.usuario"})
    Optional<Diseno> findConRelacionesByIdDiseno(Integer idDiseno);

    @EntityGraph(attributePaths = {"pedido", "pedido.cliente", "disenador", "disenador.usuario"})
    Optional<Diseno> findByPedido_IdPedido(Integer idPedido);

    /** Bandeja de trabajo de un diseñador (lo mas antiguo primero). */
    @EntityGraph(attributePaths = {"pedido", "pedido.cliente", "disenador", "disenador.usuario"})
    List<Diseno> findByDisenador_IdEmpleadoAndEstadoDisenoInOrderByFechaAsignacionAsc(
            Integer idDisenador, Collection<EstadoDiseno> estados);

    @EntityGraph(attributePaths = {"pedido", "pedido.cliente", "disenador", "disenador.usuario"})
    List<Diseno> findByEstadoDisenoInOrderByFechaAsignacionAsc(Collection<EstadoDiseno> estados);

    @Query(value = """
            SELECT COALESCE(MAX(CAST(SUBSTRING(nro_diseno FROM '^DIS-[0-9]{4}-([0-9]+)$') AS INTEGER)), 0)
            FROM diseno
            WHERE nro_diseno LIKE :prefijo
            """, nativeQuery = true)
    int ultimoCorrelativo(@Param("prefijo") String prefijoLike);

    /**
     * V21 control mensual: [mes, diseñador, asignados, aprobados, revisiones, promedio de horas de los
     * aprobados] de los diseños asignados en ese año (hora de Bolivia).
     */
    @Query(value = """
            SELECT CAST(EXTRACT(MONTH FROM d.fecha_asignacion AT TIME ZONE 'America/La_Paz') AS INTEGER) AS mes,
                   u.nombre AS disenador,
                   COUNT(*) AS asignados,
                   COUNT(*) FILTER (WHERE d.estado_diseno = 'Aprobado') AS aprobados,
                   COALESCE(SUM(d.revisiones), 0) AS revisiones,
                   ROUND(AVG(d.tiempo_respuesta_horas) FILTER (WHERE d.estado_diseno = 'Aprobado'), 1) AS promedio
            FROM diseno d
            JOIN empleado e ON e.id_empleado = d.id_disenador
            JOIN usuario u ON u.id_usuario = e.id_usuario
            WHERE EXTRACT(YEAR FROM d.fecha_asignacion AT TIME ZONE 'America/La_Paz') = :anio
            GROUP BY 1, 2
            ORDER BY 1, 2
            """, nativeQuery = true)
    java.util.List<Object[]> resumenMensual(@Param("anio") int anio);
}
