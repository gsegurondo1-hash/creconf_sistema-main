package com.creconf.backend.repository;

import com.creconf.backend.entity.SalidaTaller;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface SalidaTallerRepository extends JpaRepository<SalidaTaller, Integer> {

    /** Las que siguen fuera (sin devolver), la que vence antes primero. */
    @EntityGraph(attributePaths = {"cliente", "asesor", "asesor.usuario", "encargado", "encargado.usuario"})
    List<SalidaTaller> findByFechaDevolucionIsNullOrderByFechaCompromisoAscIdSalidaAsc();

    /** Todas, las ultimas primero (para el historial). */
    @EntityGraph(attributePaths = {"cliente", "asesor", "asesor.usuario", "encargado", "encargado.usuario"})
    List<SalidaTaller> findAllByOrderByFechaSalidaDesc(Pageable pagina);

    @Query("SELECT COUNT(s) FROM SalidaTaller s WHERE s.fechaDevolucion IS NULL AND s.fechaCompromiso = :hoy")
    long vencenHoy(@Param("hoy") LocalDate hoy);

    @Query("SELECT COUNT(s) FROM SalidaTaller s WHERE s.fechaDevolucion IS NULL AND s.fechaCompromiso < :hoy")
    long vencidas(@Param("hoy") LocalDate hoy);

    @Query(value = """
            SELECT COALESCE(MAX(CAST(SUBSTRING(nro_salida FROM '^SAL-[0-9]{4}-([0-9]+)$') AS INTEGER)), 0)
            FROM salida_taller WHERE nro_salida LIKE :prefijo
            """, nativeQuery = true)
    int ultimoCorrelativo(@Param("prefijo") String prefijoLike);
}
