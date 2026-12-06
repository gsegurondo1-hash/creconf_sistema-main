package com.creconf.backend.repository;

import com.creconf.backend.entity.Producto;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Optional;

public interface ProductoRepository extends JpaRepository<Producto, Integer>, JpaSpecificationExecutor<Producto> {

    Page<Producto> findByHabilitadoTrue(Pageable pageable);

    Page<Producto> findByHabilitadoTrueAndLinea(String linea, Pageable pageable);

    Page<Producto> findByHabilitadoTrueAndNombreContainingIgnoreCase(String nombre, Pageable pageable);

    /** V19: codigo del portafolio (unico sin distinguir mayusculas). */
    Optional<Producto> findByCodigoIgnoreCase(String codigo);
}
