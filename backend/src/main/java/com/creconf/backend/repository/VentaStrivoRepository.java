package com.creconf.backend.repository;

import com.creconf.backend.entity.VentaStrivo;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.List;

public interface VentaStrivoRepository extends JpaRepository<VentaStrivo, Integer> {

    @Query(value = """
            SELECT COALESCE(MAX(CAST(SUBSTRING(nro_venta FROM '^VTA-[0-9]{4}-([0-9]+)$') AS INTEGER)), 0)
            FROM venta_strivo WHERE nro_venta LIKE :prefijo""", nativeQuery = true)
    int ultimoCorrelativo(@Param("prefijo") String prefijo);

    List<VentaStrivo> findByFechaVentaBetweenOrderByFechaVentaDesc(OffsetDateTime desde, OffsetDateTime hasta);
}
