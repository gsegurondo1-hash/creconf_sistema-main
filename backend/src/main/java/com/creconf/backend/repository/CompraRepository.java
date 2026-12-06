package com.creconf.backend.repository;

import com.creconf.backend.entity.Compra;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface CompraRepository extends JpaRepository<Compra, Integer> {

    @EntityGraph(attributePaths = {"proveedor", "registradoPor", "detalles", "detalles.insumo"})
    Optional<Compra> findConDetallesByIdCompra(Integer idCompra);

    @EntityGraph(attributePaths = {"proveedor", "registradoPor"})
    Page<Compra> findAllByOrderByFechaCompraDesc(Pageable pageable);

    @EntityGraph(attributePaths = {"proveedor", "registradoPor"})
    Page<Compra> findByProveedor_IdProveedorOrderByFechaCompraDesc(Integer idProveedor, Pageable pageable);
}
