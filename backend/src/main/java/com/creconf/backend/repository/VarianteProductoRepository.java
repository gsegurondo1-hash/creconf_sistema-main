package com.creconf.backend.repository;

import com.creconf.backend.entity.VarianteProducto;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface VarianteProductoRepository extends JpaRepository<VarianteProducto, Integer> {

    List<VarianteProducto> findByProducto_IdProductoAndHabilitadoTrue(Integer idProducto);

    /** V19: tallas y colores de las prendas STRIVO que se venden por unidad (habilitadas). */
    @org.springframework.data.jpa.repository.Query("""
            SELECT v FROM VarianteProducto v JOIN FETCH v.producto p
            WHERE p.marca = 'STRIVO' AND p.venta = 'Por unidad' AND p.habilitado = true AND v.habilitado = true
            ORDER BY p.nombre, v.colorBase, v.talla""")
    List<VarianteProducto> variantesStrivoPorUnidad();

    Optional<VarianteProducto> findByProducto_IdProductoAndTallaAndColorBase(
            Integer idProducto, String talla, String colorBase);
}
