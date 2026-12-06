package com.creconf.backend.repository;

import com.creconf.backend.entity.MovimientoStrivo;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MovimientoStrivoRepository extends JpaRepository<MovimientoStrivo, Integer> {

    List<MovimientoStrivo> findByVariante_IdVarianteOrderByFechaDescIdMovimientoDesc(Integer idVariante);
}
