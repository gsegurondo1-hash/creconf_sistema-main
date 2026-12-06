package com.creconf.backend.repository;

import com.creconf.backend.entity.EstadoPedido;
import com.creconf.backend.entity.Pedido;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PedidoRepository extends JpaRepository<Pedido, Integer>, JpaSpecificationExecutor<Pedido> {

    /** Busqueda con filtros opcionales (PedidoService#buscar), con cliente y asesor en la misma consulta. */
    @Override
    @EntityGraph(attributePaths = {"cliente", "asesor", "asesor.usuario"})
    Page<Pedido> findAll(Specification<Pedido> filtro, Pageable pageable);


    boolean existsByNroHoja(String nroHoja);

    /**
     * Carga el pedido con cliente, asesor y detalles en UNA consulta (evita
     * el problema N+1 al armar la vista de detalle). Los items de cada
     * detalle se cargan despues en lote gracias a @BatchSize.
     */
    @EntityGraph(attributePaths = {"cliente", "asesor", "asesor.usuario",
            "detalles", "detalles.variante", "detalles.variante.producto"})
    Optional<Pedido> findConDetallesByIdPedido(Integer idPedido);

    @EntityGraph(attributePaths = {"cliente", "asesor", "asesor.usuario",
            "detalles", "detalles.variante", "detalles.variante.producto"})
    Optional<Pedido> findConDetallesByNroHoja(String nroHoja);

    // --- Listados (solo cliente y asesor, sin detalles: son para grillas) ---

    @EntityGraph(attributePaths = {"cliente", "asesor", "asesor.usuario"})
    Page<Pedido> findAllByOrderByFechaIngresoDesc(Pageable pageable);

    @EntityGraph(attributePaths = {"cliente", "asesor", "asesor.usuario"})
    Page<Pedido> findByEstadoPedidoOrderByFechaIngresoDesc(EstadoPedido estadoPedido, Pageable pageable);

    @EntityGraph(attributePaths = {"cliente", "asesor", "asesor.usuario"})
    Page<Pedido> findByCliente_IdClienteOrderByFechaIngresoDesc(Integer idCliente, Pageable pageable);

    @EntityGraph(attributePaths = {"cliente", "asesor", "asesor.usuario"})
    Page<Pedido> findByAsesor_IdEmpleadoOrderByFechaIngresoDesc(Integer idEmpleado, Pageable pageable);

    /**
     * Ultimo correlativo usado en el anio para numerar hojas PED-AAAA-NNNN.
     * Solo cuenta los nro_hoja con ese formato exacto (ignora numeraciones
     * manuales distintas).
     */
    @Query(value = """
            SELECT COALESCE(MAX(CAST(SUBSTRING(nro_hoja FROM '^PED-[0-9]{4}-([0-9]+)$') AS INTEGER)), 0)
            FROM pedido
            WHERE nro_hoja LIKE :prefijo
            """, nativeQuery = true)
    int ultimoCorrelativo(@Param("prefijo") String prefijoLike);

    /** V28: ultimo correlativo de los prospectos del año (PRO-2026-0007 -> 7), confirmados o no. */
    @Query(value = """
            SELECT COALESCE(MAX(CAST(SUBSTRING(nro_prospecto FROM '^PRO-[0-9]{4}-([0-9]+)$') AS INTEGER)), 0)
            FROM pedido
            WHERE nro_prospecto LIKE :prefijo
            """, nativeQuery = true)
    int ultimoCorrelativoProspecto(@Param("prefijo") String prefijoLike);

    /** V22: ultimo correlativo de la hoja de trabajo del año (HT-2026-0007 -> 7). */
    @Query(value = """
            SELECT COALESCE(MAX(CAST(SUBSTRING(nro_hoja_trabajo FROM '^HT-[0-9]{4}-([0-9]+)$') AS INTEGER)), 0)
            FROM pedido
            WHERE nro_hoja_trabajo LIKE :prefijo
            """, nativeQuery = true)
    int ultimoCorrelativoHojaTrabajo(@Param("prefijo") String prefijoLike);

    /** V22: lineas que usan los pedidos (filtro del reporte de tallas). */
    @Query(value = "SELECT DISTINCT linea FROM pedido ORDER BY linea", nativeQuery = true)
    java.util.List<String> lineasUsadas();

    /**
     * Rendimiento: pedidos en un estado que YA tienen lista confirmada y no empezaron por el flujo anterior
     * (una sola consulta; antes se preguntaba pedido por pedido). Para el tablero del taller.
     */
    @EntityGraph(attributePaths = {"cliente", "asesor", "asesor.usuario"})
    @Query("""
            SELECT p FROM Pedido p
            WHERE p.estadoPedido = :estado
              AND EXISTS (SELECT 1 FROM ListaConfirmada l WHERE l.pedido = p)
              AND NOT EXISTS (SELECT 1 FROM SeguimientoProduccion s WHERE s.pedido = p)
            ORDER BY p.fechaIngreso DESC""")
    List<Pedido> conListaSinFlujoAnterior(@Param("estado") EstadoPedido estado, Pageable pagina);

    /** Rendimiento: pedidos en un estado SIN lista confirmada (una sola consulta; las lineas llegan en lote). Para "Listas por cargar". */
    @EntityGraph(attributePaths = {"cliente", "asesor", "asesor.usuario"})
    @Query("""
            SELECT p FROM Pedido p
            WHERE p.estadoPedido = :estado
              AND NOT EXISTS (SELECT 1 FROM ListaConfirmada l WHERE l.pedido = p)
            ORDER BY p.fechaIngreso DESC""")
    List<Pedido> sinListaConfirmada(@Param("estado") EstadoPedido estado, Pageable pagina);

    /** Rendimiento: de estos pedidos, los que van por el flujo anterior (tienen etapas fijas y ningun paso por areas). */
    @Query("""
            SELECT p.idPedido FROM Pedido p
            WHERE p.idPedido IN :ids
              AND EXISTS (SELECT 1 FROM SeguimientoProduccion s WHERE s.pedido = p)
              AND NOT EXISTS (SELECT 1 FROM PedidoArea pa WHERE pa.pedido = p)""")
    List<Integer> idsConFlujoAnterior(@Param("ids") java.util.Collection<Integer> ids);

    /** Rendimiento: cuantos pedidos en produccion van por el flujo anterior (sin pasos del flujo por areas). */
    @Query("""
            SELECT COUNT(p) FROM Pedido p
            WHERE p.estadoPedido = :estado
              AND NOT EXISTS (SELECT 1 FROM PedidoArea pa WHERE pa.pedido = p)""")
    long sinFlujoPorAreas(@Param("estado") EstadoPedido estado);

    /** Ids de los pedidos en ciertos estados (p. ej. los que aun no se cortan). */
    @Query("SELECT p.idPedido FROM Pedido p WHERE p.estadoPedido IN :estados")
    List<Integer> idsPorEstados(@Param("estados") Collection<EstadoPedido> estados);
}
