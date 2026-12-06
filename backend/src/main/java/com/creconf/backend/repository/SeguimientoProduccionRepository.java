package com.creconf.backend.repository;

import com.creconf.backend.entity.EstadoEtapa;
import com.creconf.backend.entity.EtapaProduccion;
import com.creconf.backend.entity.SeguimientoProduccion;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface SeguimientoProduccionRepository extends JpaRepository<SeguimientoProduccion, Integer> {

    @EntityGraph(attributePaths = {"pedido", "responsable", "responsable.usuario"})
    List<SeguimientoProduccion> findByPedido_IdPedidoOrderByFechaInicioAsc(Integer idPedido);

    @EntityGraph(attributePaths = {"pedido", "responsable", "responsable.usuario"})
    Optional<SeguimientoProduccion> findConRelacionesByIdSeguimiento(Integer idSeguimiento);

    boolean existsByPedido_IdPedidoAndEtapaAndEstadoEtapa(Integer idPedido, EtapaProduccion etapa, EstadoEtapa estado);

    /** Tablero del taller: todas las etapas abiertas, la mas antigua primero. */
    @EntityGraph(attributePaths = {"pedido", "pedido.cliente", "responsable", "responsable.usuario"})
    List<SeguimientoProduccion> findByEstadoEtapaOrderByFechaInicioAsc(EstadoEtapa estado);
}
