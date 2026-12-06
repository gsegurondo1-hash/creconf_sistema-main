package com.creconf.backend.repository;

import com.creconf.backend.entity.Insumo;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import java.util.List;
import java.util.Optional;

public interface InsumoRepository extends JpaRepository<Insumo, Integer> {

    Optional<Insumo> findByCodigoSku(String codigoSku);

    boolean existsByCodigoSku(String codigoSku);

    Page<Insumo> findAllByOrderByNombreAsc(Pageable pageable);

    /** Insumos en alerta: agotados o por debajo del stock minimo. */
    @Query("SELECT i FROM Insumo i WHERE i.existenciasActuales <= i.stockMinimo ORDER BY i.existenciasActuales ASC")
    List<Insumo> findConAlerta();
}
