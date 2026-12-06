package com.creconf.backend.repository;

import com.creconf.backend.entity.Notificacion;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface NotificacionRepository extends JpaRepository<Notificacion, Integer> {

    List<Notificacion> findByUsuario_IdUsuarioOrderByLeidaAscFechaDescIdNotificacionDesc(Integer idUsuario, Pageable pagina);

    long countByUsuario_IdUsuarioAndLeidaFalse(Integer idUsuario);

    List<Notificacion> findByUsuario_IdUsuarioAndLeidaFalse(Integer idUsuario);
}
