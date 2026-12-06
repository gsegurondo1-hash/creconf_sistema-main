package com.creconf.backend.repository;

import com.creconf.backend.entity.EstadoReposicion;
import com.creconf.backend.entity.Reposicion;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface ReposicionRepository extends JpaRepository<Reposicion, Integer> {

    @EntityGraph(attributePaths = {"pedido", "producto", "empleadoReporta", "empleadoReporta.usuario"})
    List<Reposicion> findByPedido_IdPedidoOrderByFechaReporteDesc(Integer idPedido);

    @EntityGraph(attributePaths = {"pedido", "producto", "empleadoReporta", "empleadoReporta.usuario"})
    List<Reposicion> findByEstadoInOrderByFechaReporteAsc(Collection<EstadoReposicion> estados);

    long countByPedido_IdPedidoAndEstadoIn(Integer idPedido, Collection<EstadoReposicion> estados);

    /** Cuantas prendas de un producto tiene el pedido (sumando todas sus tallas/colores). */
    @Query("""
            SELECT COALESCE(SUM(d.cantidad), 0)
            FROM DetallePedido d
            WHERE d.pedido.idPedido = :idPedido AND d.variante.producto.idProducto = :idProducto
            """)
    long prendasDelProductoEnPedido(@Param("idPedido") Integer idPedido, @Param("idProducto") Integer idProducto);
}
