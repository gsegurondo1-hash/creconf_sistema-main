package com.creconf.backend.repository;

import com.creconf.backend.entity.BajadaAtc;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface BajadaAtcRepository extends JpaRepository<BajadaAtc, Integer> {

    @EntityGraph(attributePaths = {"entrega", "recibe", "recibe.usuario"})
    List<BajadaAtc> findByPedido_IdPedidoOrderByFechaDesc(Integer idPedido);

    boolean existsByPedido_IdPedidoAndCompletoTrue(Integer idPedido);

    @EntityGraph(attributePaths = {"pedido", "pedido.cliente", "entrega", "recibe", "recibe.usuario"})
    List<BajadaAtc> findAllByOrderByFechaDesc(Pageable pagina);
}
