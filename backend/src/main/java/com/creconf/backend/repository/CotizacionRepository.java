package com.creconf.backend.repository;

import com.creconf.backend.entity.Cotizacion;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface CotizacionRepository extends JpaRepository<Cotizacion, Integer> {

    @EntityGraph(attributePaths = {"cliente", "asesor", "asesor.usuario"})
    Optional<Cotizacion> findConRelacionesByIdCotizacion(Integer idCotizacion);

    @EntityGraph(attributePaths = {"cliente", "asesor", "asesor.usuario"})
    List<Cotizacion> findByCliente_IdClienteOrderByFechaEmisionDesc(Integer idCliente);

    @Query(value = """
            SELECT COALESCE(MAX(CAST(SUBSTRING(nro_proforma FROM '^PRO-[0-9]{4}-([0-9]+)$') AS INTEGER)), 0)
            FROM cotizacion WHERE nro_proforma LIKE :prefijo
            """, nativeQuery = true)
    int ultimoCorrelativo(@Param("prefijo") String prefijoLike);

    @EntityGraph(attributePaths = {"cliente", "asesor", "asesor.usuario"})
    List<Cotizacion> findAllByOrderByFechaEmisionDesc(org.springframework.data.domain.Pageable pagina);
}
