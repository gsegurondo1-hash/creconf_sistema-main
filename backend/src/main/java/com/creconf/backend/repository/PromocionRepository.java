package com.creconf.backend.repository;

import com.creconf.backend.entity.Promocion;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PromocionRepository extends JpaRepository<Promocion, Integer> {

    List<Promocion> findAllByOrderByVigenteHastaDescNombreAsc();
}
