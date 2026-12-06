package com.creconf.backend.repository;

import com.creconf.backend.entity.MovimientoInventario;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MovimientoInventarioRepository extends JpaRepository<MovimientoInventario, Integer> {

    /** Kardex: movimientos de un insumo del mas nuevo al mas viejo. */
    @EntityGraph(attributePaths = {"usuarioSolicitante", "compra", "pedido"})
    List<MovimientoInventario> findByInsumo_IdInsumoOrderByFechaHoraDescIdMovimientoDesc(Integer idInsumo);

    boolean existsByPedido_IdPedido(Integer idPedido);

    @EntityGraph(attributePaths = {"insumo"})
    List<MovimientoInventario> findByPedido_IdPedido(Integer idPedido);
}
