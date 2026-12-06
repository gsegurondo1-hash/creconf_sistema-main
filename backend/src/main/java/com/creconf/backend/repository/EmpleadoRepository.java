package com.creconf.backend.repository;

import com.creconf.backend.entity.Empleado;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface EmpleadoRepository extends JpaRepository<Empleado, Integer> {

    List<Empleado> findByAreaResponsableAndHabilitadoTrue(String areaResponsable);

    Optional<Empleado> findByUsuario_IdUsuario(Integer idUsuario);

    List<Empleado> findByHabilitadoTrue();
}
