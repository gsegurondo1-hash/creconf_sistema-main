package com.creconf.backend.repository;

import com.creconf.backend.entity.DisenoMuestra;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface DisenoMuestraRepository extends JpaRepository<DisenoMuestra, Integer> {

    List<DisenoMuestra> findByDiseno_IdDisenoOrderByVersionDesc(Integer idDiseno);

    Optional<DisenoMuestra> findByDiseno_IdDisenoAndVersion(Integer idDiseno, Integer version);

    @Query("SELECT COALESCE(MAX(m.version), 0) FROM DisenoMuestra m WHERE m.diseno.idDiseno = :id")
    int ultimaVersion(@Param("id") Integer idDiseno);
}
