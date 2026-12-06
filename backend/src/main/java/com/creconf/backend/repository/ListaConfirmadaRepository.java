package com.creconf.backend.repository;

import com.creconf.backend.entity.ListaConfirmada;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface ListaConfirmadaRepository extends JpaRepository<ListaConfirmada, Integer> {

    /** La version vigente (la ultima). */
    @EntityGraph(attributePaths = {"pedido", "coordinador", "archivoRespaldo"})
    Optional<ListaConfirmada> findFirstByPedido_IdPedidoOrderByVersionDesc(Integer idPedido);

    @EntityGraph(attributePaths = {"pedido", "coordinador", "archivoRespaldo"})
    Optional<ListaConfirmada> findByPedido_IdPedidoAndVersion(Integer idPedido, Integer version);

    @EntityGraph(attributePaths = {"coordinador"})
    List<ListaConfirmada> findByPedido_IdPedidoOrderByVersionDesc(Integer idPedido);

    boolean existsByPedido_IdPedido(Integer idPedido);

    @Query("SELECT COALESCE(MAX(l.version), 0) FROM ListaConfirmada l WHERE l.pedido.idPedido = :idPedido")
    int ultimaVersion(@Param("idPedido") Integer idPedido);

    /** Ids de las versiones vigentes (la ultima de cada pedido), las mas recientes primero. */
    @Query(value = """
            SELECT id_lista FROM (
                SELECT DISTINCT ON (id_pedido) id_lista, fecha
                FROM lista_confirmada ORDER BY id_pedido, version DESC
            ) v ORDER BY fecha DESC LIMIT :maximo
            """, nativeQuery = true)
    List<Integer> vigentesRecientes(@Param("maximo") int maximo);

    /**
     * Unidades por molde, talla y tipo de prenda de las listas vigentes de los pedidos cuya PRIMERA
     * confirmacion cae en el periodo (hora de Bolivia). Filas: [molde, talla, tipo, unidades].
     */
    @Query(value = """
            WITH vigente AS (
                SELECT DISTINCT ON (id_pedido) id_lista, id_pedido
                FROM lista_confirmada ORDER BY id_pedido, version DESC
            ), primera AS (
                SELECT id_pedido, MIN(fecha) AS fecha FROM lista_confirmada GROUP BY id_pedido
            )
            SELECT d.molde, d.talla, t.nombre, SUM(d.cantidad) AS unidades
            FROM vigente v
            JOIN primera pr ON pr.id_pedido = v.id_pedido
            JOIN pedido p ON p.id_pedido = v.id_pedido
            JOIN lista_confirmada_detalle d ON d.id_lista = v.id_lista
            JOIN tipo_prenda_lista t ON t.id_tipo_prenda = d.id_tipo_prenda
            WHERE CAST(pr.fecha AT TIME ZONE 'America/La_Paz' AS DATE) BETWEEN :desde AND :hasta
              AND p.estado_pedido <> 'Cancelado'
              AND (CAST(:linea AS VARCHAR) IS NULL OR p.linea = CAST(:linea AS VARCHAR))
              AND (CAST(:idCliente AS INTEGER) IS NULL OR p.id_cliente = CAST(:idCliente AS INTEGER))
            GROUP BY d.molde, d.talla, t.nombre
            """, nativeQuery = true)
    List<Object[]> unidades(@Param("desde") LocalDate desde, @Param("hasta") LocalDate hasta,
                            @Param("linea") String linea, @Param("idCliente") Integer idCliente);

    /** Pedidos (no cancelados) con lista en el periodo, para el pie del reporte. */
    @Query(value = """
            SELECT COUNT(*) FROM (
                SELECT l.id_pedido, MIN(l.fecha) AS fecha FROM lista_confirmada l GROUP BY l.id_pedido
            ) pr JOIN pedido p ON p.id_pedido = pr.id_pedido
            WHERE CAST(pr.fecha AT TIME ZONE 'America/La_Paz' AS DATE) BETWEEN :desde AND :hasta
              AND p.estado_pedido <> 'Cancelado'
              AND (CAST(:linea AS VARCHAR) IS NULL OR p.linea = CAST(:linea AS VARCHAR))
              AND (CAST(:idCliente AS INTEGER) IS NULL OR p.id_cliente = CAST(:idCliente AS INTEGER))
            """, nativeQuery = true)
    long pedidosEnPeriodo(@Param("desde") LocalDate desde, @Param("hasta") LocalDate hasta,
                          @Param("linea") String linea, @Param("idCliente") Integer idCliente);
}
