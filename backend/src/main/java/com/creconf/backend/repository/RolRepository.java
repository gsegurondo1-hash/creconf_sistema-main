package com.creconf.backend.repository;

import com.creconf.backend.entity.Rol;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface RolRepository extends JpaRepository<Rol, Integer> {
    Optional<Rol> findByNombre(String nombre);
    List<Rol> findByHabilitadoTrue();
}
