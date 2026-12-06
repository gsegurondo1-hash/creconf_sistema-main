package com.creconf.backend.repository;

import com.creconf.backend.entity.FichaTecnica;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface FichaTecnicaRepository extends JpaRepository<FichaTecnica, Integer> {

    @EntityGraph(attributePaths = {"insumo", "producto"})
    List<FichaTecnica> findByProducto_IdProductoOrderByIdFichaTecnicaAsc(Integer idProducto);

    Optional<FichaTecnica> findByProducto_IdProductoAndInsumo_IdInsumo(Integer idProducto, Integer idInsumo);

    /** Fila de requerimiento: insumo y cantidad necesaria (con merma, redondeada hacia arriba). */
    interface Requerimiento {
        Integer getIdInsumo();
        BigDecimal getCantidad();
    }

    /**
     * Insumos que necesitan los pedidos indicados, segun la ficha tecnica de
     * cada producto: prendas x cantidad por prenda x (1 + merma%). Se
     * redondea hacia ARRIBA al centesimo para no quedarse corto de tela.
     */
    @Query(value = """
            SELECT ft.id_insumo AS idInsumo,
                   CEIL(SUM(dp.cantidad * ft.cantidad_estimada * (1 + ft.merma_permitida_porcentaje / 100)) * 100) / 100
                       AS cantidad
            FROM detalle_pedido dp
            JOIN variante_producto vp ON vp.id_variante = dp.id_variante
            JOIN ficha_tecnica ft ON ft.id_producto = vp.id_producto
            WHERE dp.id_pedido IN (:idsPedido)
            GROUP BY ft.id_insumo
            ORDER BY ft.id_insumo
            """, nativeQuery = true)
    List<Requerimiento> requerimientosDe(@Param("idsPedido") Collection<Integer> idsPedido);
}
