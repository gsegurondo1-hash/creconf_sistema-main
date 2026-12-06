package com.creconf.backend.repository;

import com.creconf.backend.entity.Usuario;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Optional;

public interface UsuarioRepository extends JpaRepository<Usuario, Integer> {
    /** Sin distinguir mayusculas; usa el indice unico sobre lower(email) (V13). */
    @Query("SELECT u FROM Usuario u JOIN FETCH u.rol WHERE lower(u.email) = lower(:email)")
    Optional<Usuario> buscarPorCorreo(@Param("email") String email);

    @Query("SELECT COUNT(u) > 0 FROM Usuario u WHERE lower(u.email) = lower(:email)")
    boolean existeCorreo(@Param("email") String email);

    /** Sin distinguir mayusculas; usa el indice unico sobre lower(username) (V12). */
    @Query("SELECT u FROM Usuario u JOIN FETCH u.rol WHERE lower(u.username) = lower(:username)")
    Optional<Usuario> buscarPorUsername(@Param("username") String username);

    /**
     * Administradores que pueden entrar (usuario habilitado y, si tiene empleado,
     * habilitado tambien), sin contar al usuario dado.
     */
    @Query("""
            SELECT COUNT(u) FROM Usuario u
            WHERE u.rol.nombre = 'Administrador' AND u.habilitado = true AND u.idUsuario <> :idUsuario
              AND NOT EXISTS (SELECT e FROM Empleado e WHERE e.usuario = u AND e.habilitado = false)""")
    long contarOtrosAdministradoresActivos(@Param("idUsuario") Integer idUsuario);

    /** V22: ids de los usuarios habilitados de un rol (para avisarles en la campana). */
    @Query("SELECT u.idUsuario FROM Usuario u WHERE u.rol.nombre = :rol AND u.habilitado = true")
    java.util.List<Integer> idsActivosDelRol(@Param("rol") String nombreRolBd);

    @Query("SELECT COUNT(u) > 0 FROM Usuario u WHERE lower(u.username) = lower(:username)")
    boolean existeUsername(@Param("username") String username);
}
