package com.creconf.backend.repository;

import com.creconf.backend.entity.AreaTaller;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface AreaTallerRepository extends JpaRepository<AreaTaller, Integer> {

    @Query("SELECT a FROM AreaTaller a ORDER BY a.orden, a.idArea")
    List<AreaTaller> todasEnOrden();

    boolean existsByNombreIgnoreCase(String nombre);

    @Query("SELECT COALESCE(MAX(a.orden), 0) FROM AreaTaller a")
    int ultimoOrden();
}
