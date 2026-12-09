package com.creconf.backend.repository;

import com.creconf.backend.entity.Compra;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

public interface CompraRepository extends JpaRepository<Compra, Integer> {

    @EntityGraph(attributePaths = {"proveedor", "registradoPor", "detalles", "detalles.insumo"})
    Optional<Compra> findConDetallesByIdCompra(Integer idCompra);

    @EntityGraph(attributePaths = {"proveedor", "registradoPor"})
    Page<Compra> findAllByOrderByFechaCompraDesc(Pageable pageable);

    /** CU30: compras de un proveedor entre dos momentos (desde incluido, hasta excluido), con sus insumos. */
    @EntityGraph(attributePaths = {"proveedor", "registradoPor", "detalles", "detalles.insumo"})
    @Query("""
            SELECT DISTINCT c FROM Compra c
            WHERE c.proveedor.idProveedor = :idProveedor
              AND c.fechaCompra >= :desde AND c.fechaCompra < :hasta
            ORDER BY c.fechaCompra DESC, c.idCompra DESC
            """)
    List<Compra> delProveedorEntre(@Param("idProveedor") Integer idProveedor, @Param("desde") OffsetDateTime desde,
                                   @Param("hasta") OffsetDateTime hasta);

    @EntityGraph(attributePaths = {"proveedor", "registradoPor"})
    Page<Compra> findByProveedor_IdProveedorOrderByFechaCompraDesc(Integer idProveedor, Pageable pageable);
}
