package com.creconf.backend.repository;

import com.creconf.backend.entity.Alianza;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AlianzaRepository extends JpaRepository<Alianza, Integer> {

    List<Alianza> findAllByOrderByNombreAsc();

    Optional<Alianza> findByNombreIgnoreCase(String nombre);
}
