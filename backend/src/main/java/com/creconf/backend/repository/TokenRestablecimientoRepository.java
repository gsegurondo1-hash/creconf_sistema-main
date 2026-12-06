package com.creconf.backend.repository;

import com.creconf.backend.entity.TokenRestablecimiento;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

public interface TokenRestablecimientoRepository extends JpaRepository<TokenRestablecimiento, Long> {

    @Query("SELECT t FROM TokenRestablecimiento t JOIN FETCH t.usuario u JOIN FETCH u.rol WHERE t.tokenHash = :hash")
    Optional<TokenRestablecimiento> buscarPorHash(@Param("hash") String hash);

    /** Todos los tokens de un usuario (para borrarlos junto con el). */
    List<TokenRestablecimiento> findByUsuario_IdUsuario(Integer idUsuario);

    /** Tokens aun sin usar de un usuario (para invalidarlos). */
    List<TokenRestablecimiento> findByUsuario_IdUsuarioAndFechaUsoIsNull(Integer idUsuario);

    /** Cuantos enlaces de ese tipo se le crearon al usuario desde la fecha dada (limite por hora). */
    @Query("""
            SELECT COUNT(t) FROM TokenRestablecimiento t
            WHERE t.usuario.idUsuario = :idUsuario AND t.tipo = :tipo AND t.fechaCreacion > :desde""")
    long contarDesde(@Param("idUsuario") Integer idUsuario, @Param("tipo") String tipo,
                     @Param("desde") OffsetDateTime desde);
}
