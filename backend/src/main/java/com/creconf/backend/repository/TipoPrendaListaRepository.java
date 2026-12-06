package com.creconf.backend.repository;

import com.creconf.backend.entity.TipoPrendaLista;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface TipoPrendaListaRepository extends JpaRepository<TipoPrendaLista, Integer> {

    List<TipoPrendaLista> findByHabilitadoTrueOrderByOrdenAscNombreAsc();

    boolean existsByNombreIgnoreCase(String nombre);

    @Query("SELECT COALESCE(MAX(t.orden), 0) FROM TipoPrendaLista t")
    int ultimoOrden();
}
