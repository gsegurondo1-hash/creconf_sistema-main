package com.creconf.backend.repository;

import com.creconf.backend.entity.StockStrivo;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface StockStrivoRepository extends JpaRepository<StockStrivo, Integer> {

    /** Cantidad actual leida de la BD (la mueve el trigger: no se usa la entidad que pueda estar en memoria). */
    @Query("SELECT s.cantidad FROM StockStrivo s WHERE s.idVariante = :id")
    Optional<Integer> cantidadDe(@Param("id") Integer idVariante);

    /** [idVariante, cantidad, stockMinimo] leidos de la BD. */
    @Query("SELECT s.idVariante, s.cantidad, s.stockMinimo FROM StockStrivo s WHERE s.idVariante IN :ids")
    List<Object[]> stockDe(@Param("ids") Collection<Integer> idsVariante);
}
