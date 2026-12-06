package com.creconf.backend.repository;

import com.creconf.backend.entity.DisenoPautaImagen;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DisenoPautaImagenRepository extends JpaRepository<DisenoPautaImagen, Integer> {

    List<DisenoPautaImagen> findByDiseno_IdDisenoOrderByIdPautaImagen(Integer idDiseno);

    long countByDiseno_IdDiseno(Integer idDiseno);
}
