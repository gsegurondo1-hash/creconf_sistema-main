package com.creconf.backend.repository;

import com.creconf.backend.entity.EstadoFactura;
import com.creconf.backend.entity.Factura;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface FacturaRepository extends JpaRepository<Factura, Integer> {

    boolean existsByPedido_IdPedidoAndEstado(Integer idPedido, EstadoFactura estado);

    /** Todas las facturas de un pedido (la emitida y las anuladas), la mas nueva primero. */
    @EntityGraph(attributePaths = {"pedido"})
    List<Factura> findByPedido_IdPedidoOrderByIdFacturaDesc(Integer idPedido);

    @EntityGraph(attributePaths = {"pedido"})
    Page<Factura> findAllByOrderByIdFacturaDesc(Pageable pageable);

    @Query(value = """
            SELECT COALESCE(MAX(CAST(SUBSTRING(nro_factura FROM '^FAC-[0-9]{4}-([0-9]+)$') AS INTEGER)), 0)
            FROM factura WHERE nro_factura LIKE :prefijo
            """, nativeQuery = true)
    int ultimoCorrelativo(@Param("prefijo") String prefijoLike);
}
