package com.creconf.backend.repository;

import com.creconf.backend.entity.DespachoAgenda;
import com.creconf.backend.entity.EstadoDespacho;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface DespachoAgendaRepository extends JpaRepository<DespachoAgenda, Integer> {

    @EntityGraph(attributePaths = {"pedido", "pedido.cliente", "usuarioRegistra", "usuarioEntrega"})
    Optional<DespachoAgenda> findConRelacionesByIdAgenda(Integer idAgenda);

    @EntityGraph(attributePaths = {"pedido", "pedido.cliente", "usuarioRegistra", "usuarioEntrega"})
    Optional<DespachoAgenda> findByPedido_IdPedido(Integer idPedido);

    boolean existsByPedido_IdPedido(Integer idPedido);

    /** Rendimiento: de estos pedidos, cuales ya tienen despacho (una consulta en vez de una por pedido). */
    @Query("SELECT d.pedido.idPedido FROM DespachoAgenda d WHERE d.pedido.idPedido IN :ids")
    List<Integer> idsPedidoConDespacho(@Param("ids") Collection<Integer> ids);

    /** Agenda de un rango de fechas, en orden de salida. */
    @EntityGraph(attributePaths = {"pedido", "pedido.cliente", "usuarioRegistra", "usuarioEntrega"})
    List<DespachoAgenda> findByFechaProgramadaBetweenOrderByFechaProgramadaAsc(OffsetDateTime desde, OffsetDateTime hasta);

    @EntityGraph(attributePaths = {"pedido", "pedido.cliente", "usuarioRegistra", "usuarioEntrega"})
    List<DespachoAgenda> findByEstadoDespachoInOrderByFechaProgramadaAsc(Collection<EstadoDespacho> estados);

    /** Entregados desde una fecha, el mas reciente primero. */
    @EntityGraph(attributePaths = {"pedido", "pedido.cliente", "usuarioRegistra", "usuarioEntrega"})
    List<DespachoAgenda> findByEstadoDespachoAndFechaEntregadoGreaterThanEqualOrderByFechaEntregadoDesc(
            EstadoDespacho estado, OffsetDateTime desde);

    /** Pedidos 'Listo para Despacho' que aun no tienen su entrega programada. */
    @Query(value = """
            SELECT COUNT(*) FROM pedido p
            WHERE p.estado_pedido = 'Listo para Despacho'
              AND NOT EXISTS (SELECT 1 FROM despacho_agenda d WHERE d.id_pedido = p.id_pedido)
            """, nativeQuery = true)
    long listosSinProgramar();

    /** Repartidores ya usados (para sugerirlos al registrar una salida). */
    @Query("SELECT DISTINCT d.repartidor FROM DespachoAgenda d WHERE d.repartidor IS NOT NULL ORDER BY d.repartidor")
    List<String> repartidoresUsados();

    @Query(value = """
            SELECT COALESCE(MAX(CAST(SUBSTRING(nro_constancia FROM '^CE-[0-9]{4}-([0-9]+)$') AS INTEGER)), 0)
            FROM despacho_agenda WHERE nro_constancia LIKE :prefijo
            """, nativeQuery = true)
    int ultimaConstancia(@Param("prefijo") String prefijoLike);
}
