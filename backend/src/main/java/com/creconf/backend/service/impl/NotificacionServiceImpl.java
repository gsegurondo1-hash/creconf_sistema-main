package com.creconf.backend.service.impl;

import com.creconf.backend.dto.Notificaciones;
import com.creconf.backend.entity.Notificacion;
import com.creconf.backend.exception.RecursoNoEncontradoException;
import com.creconf.backend.repository.NotificacionRepository;
import com.creconf.backend.repository.UsuarioRepository;
import com.creconf.backend.service.NotificacionService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;

@Service
@Validated
@RequiredArgsConstructor
@Transactional
public class NotificacionServiceImpl implements NotificacionService {

    private final NotificacionRepository notificacionRepository;
    private final UsuarioRepository usuarioRepository;
    private final Clock clock;

    @Override
    public void notificar(Integer idUsuario, String tipo, String titulo, String mensaje, String ruta) {
        notificacionRepository.save(Notificacion.builder()
                .usuario(usuarioRepository.getReferenceById(idUsuario))
                .tipo(tipo).titulo(titulo).mensaje(mensaje).ruta(ruta)
                .build());
    }

    @Override
    @Transactional(readOnly = true)
    public List<Notificaciones> recientes(Integer idUsuario, int maximo) {
        return notificacionRepository.findByUsuario_IdUsuarioOrderByLeidaAscFechaDescIdNotificacionDesc(idUsuario, PageRequest.of(0, Math.max(1, maximo)))
                .stream()
                .map(n -> new Notificaciones(n.getIdNotificacion(), n.getTipo(), n.getTitulo(), n.getMensaje(), n.getRuta(),
                        Boolean.TRUE.equals(n.getLeida()), n.getFecha()))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public long sinLeer(Integer idUsuario) {
        return notificacionRepository.countByUsuario_IdUsuarioAndLeidaFalse(idUsuario);
    }

    @Override
    public void marcarLeida(Integer idNotificacion, Integer idUsuario) {
        Notificacion n = notificacionRepository.findById(idNotificacion)
                .filter(x -> x.getUsuario().getIdUsuario().equals(idUsuario))
                .orElseThrow(() -> new RecursoNoEncontradoException("Aviso no encontrado: " + idNotificacion));
        if (!Boolean.TRUE.equals(n.getLeida())) {
            n.setLeida(true);
            n.setFechaLeida(OffsetDateTime.now(clock));
        }
    }

    @Override
    public void marcarTodasLeidas(Integer idUsuario) {
        OffsetDateTime ahora = OffsetDateTime.now(clock);
        notificacionRepository.findByUsuario_IdUsuarioAndLeidaFalse(idUsuario).forEach(n -> {
            n.setLeida(true);
            n.setFechaLeida(ahora);
        });
    }
}
