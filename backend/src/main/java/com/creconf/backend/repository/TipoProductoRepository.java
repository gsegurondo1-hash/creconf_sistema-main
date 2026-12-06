package com.creconf.backend.repository;

import com.creconf.backend.entity.TipoProducto;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface TipoProductoRepository extends JpaRepository<TipoProducto, Integer> {
    Optional<TipoProducto> findByNombre(String nombre);
    List<TipoProducto> findByHabilitadoTrue();
}
