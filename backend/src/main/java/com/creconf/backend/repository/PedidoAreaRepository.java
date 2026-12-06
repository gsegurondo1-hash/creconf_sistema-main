package com.creconf.backend.repository;

import com.creconf.backend.entity.PedidoArea;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.List;

public interface PedidoAreaRepository extends JpaRepository<PedidoArea, Integer> {

    @EntityGraph(attributePaths = {"area", "registroEntrada", "registroSalida"})
    List<PedidoArea> findByPedido_IdPedidoOrderByOrden(Integer idPedido);

    boolean existsByPedido_IdPedido(Integer idPedido);

    long countByArea_IdArea(Integer idArea);

    /** Recorridos de los pedidos en el taller (no entregados ni cancelados) que ya empezaron. */
    @EntityGraph(attributePaths = {"area", "pedido", "pedido.cliente"})
    @Query("""
            SELECT pa FROM PedidoArea pa
            WHERE pa.pedido.estadoPedido = :estado
            ORDER BY pa.pedido.idPedido, pa.orden
            """)
    List<PedidoArea> deLosPedidosEn(@Param("estado") com.creconf.backend.entity.EstadoPedido estado);

    /** Pasos cerrados (con salida) en el periodo, para las metricas por area. */
    @EntityGraph(attributePaths = {"area"})
    @Query("SELECT pa FROM PedidoArea pa WHERE pa.salida IS NOT NULL AND pa.salida >= :desde AND pa.salida < :hasta")
    List<PedidoArea> cerradosEntre(@Param("desde") OffsetDateTime desde, @Param("hasta") OffsetDateTime hasta);
}
