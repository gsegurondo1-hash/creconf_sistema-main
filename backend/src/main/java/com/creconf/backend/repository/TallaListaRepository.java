package com.creconf.backend.repository;

import com.creconf.backend.entity.TallaLista;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface TallaListaRepository extends JpaRepository<TallaLista, Integer> {

    @Query("SELECT t FROM TallaLista t ORDER BY t.molde, t.orden, t.idTalla")
    List<TallaLista> todasEnOrden();

    @Query("SELECT t FROM TallaLista t WHERE t.molde = :molde ORDER BY t.orden, t.idTalla")
    List<TallaLista> delMolde(@Param("molde") String molde);

    boolean existsByMoldeAndNombreIgnoreCase(String molde, String nombre);

    @Query("SELECT COALESCE(MAX(t.orden), 0) FROM TallaLista t WHERE t.molde = :molde")
    int ultimoOrden(@Param("molde") String molde);

    /** En cuantas versiones de listas se uso esa talla (por su nombre actual). */
    @Query(value = """
            SELECT COUNT(DISTINCT id_lista) FROM lista_confirmada_detalle
            WHERE molde = :molde AND lower(talla) = lower(:nombre)
            """, nativeQuery = true)
    long usos(@Param("molde") String molde, @Param("nombre") String nombre);
}
