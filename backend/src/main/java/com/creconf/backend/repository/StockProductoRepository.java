package com.creconf.backend.repository;

import com.creconf.backend.entity.StockProducto;
import com.creconf.backend.entity.TipoAlmacen;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface StockProductoRepository extends JpaRepository<StockProducto, Integer> {

    @EntityGraph(attributePaths = {"producto", "pedidoOrigen"})
    List<StockProducto> findAllByOrderByFechaIngresoDesc();

    @EntityGraph(attributePaths = {"producto", "pedidoOrigen"})
    List<StockProducto> findByTipoAlmacenOrderByFechaIngresoDesc(TipoAlmacen tipo);
}
