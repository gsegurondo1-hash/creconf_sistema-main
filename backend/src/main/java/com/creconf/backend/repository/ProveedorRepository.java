package com.creconf.backend.repository;

import com.creconf.backend.entity.Proveedor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProveedorRepository extends JpaRepository<Proveedor, Integer> {
    Page<Proveedor> findByHabilitadoTrue(Pageable pageable);
}
