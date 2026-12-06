package com.creconf.backend.repository;

import com.creconf.backend.entity.Bitacora;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface BitacoraRepository extends JpaRepository<Bitacora, Long>, JpaSpecificationExecutor<Bitacora> {

    /** Busqueda con filtros (BitacoraService#buscar), con el usuario en la misma consulta. */
    @Override
    @EntityGraph(attributePaths = {"usuario"})
    Page<Bitacora> findAll(Specification<Bitacora> filtro, Pageable pageable);

    @Query("SELECT DISTINCT b.tablaAfectada FROM Bitacora b ORDER BY b.tablaAfectada")
    List<String> tablasConEventos();


    Page<Bitacora> findByTablaAfectadaAndRegistroAfectadoOrderByFechaEventoDesc(
            String tablaAfectada, Integer registroAfectado, Pageable pageable);

    Page<Bitacora> findAllByOrderByFechaEventoDesc(Pageable pageable);
}
