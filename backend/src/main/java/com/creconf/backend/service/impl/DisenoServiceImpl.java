package com.creconf.backend.service.impl;

import com.creconf.backend.dto.AsignarDisenoRequest;
import com.creconf.backend.dto.Archivos;
import com.creconf.backend.dto.DisenoResponse;
import com.creconf.backend.dto.Disenos;
import com.creconf.backend.entity.*;
import com.creconf.backend.exception.RecursoNoEncontradoException;
import com.creconf.backend.exception.ReglaDeNegocioException;
import com.creconf.backend.repository.DisenoMuestraRepository;
import com.creconf.backend.repository.DisenoPautaImagenRepository;
import com.creconf.backend.repository.DisenoRepository;
import com.creconf.backend.repository.UsuarioRepository;
import com.creconf.backend.repository.EmpleadoRepository;
import com.creconf.backend.repository.PedidoRepository;
import com.creconf.backend.service.ArchivoService;
import com.creconf.backend.service.DisenoService;
import com.creconf.backend.service.NotificacionService;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static com.creconf.backend.service.impl.ReglasComunes.empleadoActivoDeArea;
import static com.creconf.backend.service.impl.ReglasComunes.limpiar;

@Service
@Validated
@RequiredArgsConstructor
@Transactional
public class DisenoServiceImpl implements DisenoService {

    private static final Set<EstadoDiseno> SIN_APROBAR =
            EnumSet.of(EstadoDiseno.PENDIENTE, EstadoDiseno.EN_PROCESO, EstadoDiseno.RECHAZADO);

    private final DisenoRepository disenoRepository;
    private final PedidoRepository pedidoRepository;
    private final EmpleadoRepository empleadoRepository;
    private final EntityManager entityManager;
    private final DisenoPautaImagenRepository pautaImagenRepository;
    private final DisenoMuestraRepository muestraRepository;
    private final UsuarioRepository usuarioRepository;
    private final ArchivoService archivoService;
    private final NotificacionService notificaciones;
    private final Clock clock;

    @Override
    public DisenoResponse asignar(AsignarDisenoRequest request) {
        Pedido pedido = pedidoRepository.findById(request.idPedido())
                .orElseThrow(() -> new RecursoNoEncontradoException("Pedido no encontrado: " + request.idPedido()));
        Empleado disenador = empleadoActivoDeArea(empleadoRepository, request.idDisenador(),
                Set.of(Areas.DISENO), "diseñador");

        EstadoPedido estado = pedido.getEstadoPedido();
        if (estado != EstadoPedido.REGISTRADO && estado != EstadoPedido.COORDINANDO_DISENO) {
            throw new ReglaDeNegocioException("El pedido " + pedido.getNroHoja() + " esta '" + estado.getValorBd()
                    + "'; el diseñador solo se asigna mientras se coordina el diseño");
        }

        Diseno diseno = disenoRepository.findByPedido_IdPedido(pedido.getIdPedido()).orElse(null);
        if (diseno == null) {
            diseno = Diseno.builder()
                    .nroDiseno(siguienteNroDiseno())
                    .pedido(pedido)
                    .disenador(disenador)
                    .build();
        } else {
            diseno.setDisenador(disenador); // reasignacion (el diseño aun no esta aprobado)
        }
        pedido.setEstadoPedido(EstadoPedido.COORDINANDO_DISENO);

        disenoRepository.saveAndFlush(diseno);
        pedidoRepository.saveAndFlush(pedido);
        return toResponse(diseno);
    }

    @Override
    public DisenoResponse iniciarTrabajo(Integer idDiseno) {
        Diseno d = obtener(idDiseno);
        exigirPedidoEnCoordinacion(d);
        if (d.getEstadoDiseno() == EstadoDiseno.EN_PROCESO) {
            return toResponse(d);
        }
        if (d.getEstadoDiseno() != EstadoDiseno.PENDIENTE && d.getEstadoDiseno() != EstadoDiseno.RECHAZADO) {
            throw new ReglaDeNegocioException("El diseño " + d.getNroDiseno() + " esta '"
                    + d.getEstadoDiseno().getValorBd() + "' y no se puede retomar");
        }
        d.setEstadoDiseno(EstadoDiseno.EN_PROCESO);
        return toResponse(disenoRepository.saveAndFlush(d));
    }

    @Override
    public DisenoResponse subirMuestra(Integer idDiseno, String archivoMuestraUrl) {
        Diseno d = obtener(idDiseno);
        if (d.getEstadoDiseno() == EstadoDiseno.APROBADO) {
            throw new ReglaDeNegocioException("El diseño " + d.getNroDiseno() + " ya esta aprobado; no se cambia la muestra");
        }
        d.setArchivoMuestraUrl(archivoMuestraUrl.trim());
        return toResponse(disenoRepository.saveAndFlush(d));
    }

    @Override
    public DisenoResponse aprobar(Integer idDiseno) {
        Diseno d = obtener(idDiseno);
        exigirPedidoEnCoordinacion(d);
        exigirEnProceso(d, "aprobar");
        if (!d.tieneMuestra()) {
            throw new ReglaDeNegocioException("El diseño " + d.getNroDiseno()
                    + " no tiene muestra cargada; el cliente tiene que ver algo para aprobarlo");
        }
        d.setEstadoDiseno(EstadoDiseno.APROBADO);
        disenoRepository.saveAndFlush(d);
        entityManager.refresh(d.getPedido()); // el trigger lo paso a 'Diseño Aprobado'
        return toResponse(d);
    }

    @Override
    public DisenoResponse rechazar(Integer idDiseno, String observacionesCliente) {
        Diseno d = obtener(idDiseno);
        exigirPedidoEnCoordinacion(d);
        exigirEnProceso(d, "rechazar");
        d.setEstadoDiseno(EstadoDiseno.RECHAZADO);
        d.setObservacionesCliente(limpiar(observacionesCliente));
        return toResponse(disenoRepository.saveAndFlush(d)); // el trigger suma la revision
    }

    @Override
    @Transactional(readOnly = true)
    public DisenoResponse buscarPorId(Integer idDiseno) {
        return toResponse(obtener(idDiseno));
    }

    @Override
    @Transactional(readOnly = true)
    public DisenoResponse buscarPorPedido(Integer idPedido) {
        return toResponse(disenoRepository.findByPedido_IdPedido(idPedido)
                .orElseThrow(() -> new RecursoNoEncontradoException("El pedido " + idPedido + " no tiene diseño asignado")));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<DisenoResponse> delPedido(Integer idPedido) {
        return disenoRepository.findByPedido_IdPedido(idPedido).map(this::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public List<DisenoResponse> bandejaDelDisenador(Integer idDisenador) {
        return disenoRepository.findByDisenador_IdEmpleadoAndEstadoDisenoInOrderByFechaAsignacionAsc(idDisenador, SIN_APROBAR)
                .stream().map(this::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<DisenoResponse> listarPendientes() {
        return disenoRepository.findByEstadoDisenoInOrderByFechaAsignacionAsc(SIN_APROBAR)
                .stream().map(this::toResponse).toList();
    }

    // ------------------------------------------------------------------ V21: pautas

    @Override
    public DisenoResponse guardarPautas(Integer idDiseno, String texto) {
        Diseno d = obtener(idDiseno);
        exigirSinAprobar(d, "cambiar las pautas");
        d.setPautasTexto(limpiar(texto));
        return toResponse(disenoRepository.saveAndFlush(d));
    }

    @Override
    public Disenos.PautaImagen agregarPautaImagen(Integer idDiseno, Archivos.Subido imagen, Integer idUsuario) {
        Diseno d = obtener(idDiseno);
        exigirSinAprobar(d, "agregar referencias");
        Integer idArchivo = archivoService.guardarImagen(imagen, "pautas", idUsuario);
        DisenoPautaImagen p = pautaImagenRepository.saveAndFlush(DisenoPautaImagen.builder()
                .diseno(d)
                .archivo(entityManager.getReference(Archivo.class, idArchivo))
                .subidaPor(idUsuario == null ? null : usuarioRepository.getReferenceById(idUsuario))
                .build());
        entityManager.refresh(p);
        return toPauta(p);
    }

    @Override
    public void quitarPautaImagen(Integer idPautaImagen) {
        DisenoPautaImagen p = pautaImagenRepository.findById(idPautaImagen)
                .orElseThrow(() -> new RecursoNoEncontradoException("Referencia no encontrada: " + idPautaImagen));
        exigirSinAprobar(p.getDiseno(), "quitar referencias");
        pautaImagenRepository.delete(p);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Disenos.PautaImagen> pautasImagen(Integer idDiseno) {
        return pautaImagenRepository.findByDiseno_IdDisenoOrderByIdPautaImagen(idDiseno).stream().map(this::toPauta).toList();
    }

    // ------------------------------------------------------------------ V21: muestras como imagen

    @Override
    public DisenoResponse subirMuestraImagen(Integer idDiseno, Archivos.Subido imagen, String comentario, Integer idUsuario) {
        Diseno d = obtener(idDiseno);
        exigirSinAprobar(d, "cambiar la muestra");
        exigirPedidoEnCoordinacion(d);
        Integer idArchivo = archivoService.guardarImagen(imagen, "muestras", idUsuario);
        Archivo archivo = entityManager.getReference(Archivo.class, idArchivo);
        int version = muestraRepository.ultimaVersion(idDiseno) + 1;
        muestraRepository.saveAndFlush(DisenoMuestra.builder()
                .diseno(d).version(version).archivo(archivo).comentario(limpiar(comentario))
                .subidaPor(idUsuario == null ? null : usuarioRepository.getReferenceById(idUsuario))
                .build());
        d.setArchivoMuestra(archivo);
        // cargar la muestra es trabajar en el diseño: si estaba pendiente o con cambios pedidos, queda en proceso
        if (d.getEstadoDiseno() == EstadoDiseno.PENDIENTE || d.getEstadoDiseno() == EstadoDiseno.RECHAZADO) {
            d.setEstadoDiseno(EstadoDiseno.EN_PROCESO);
        }
        disenoRepository.saveAndFlush(d);
        entityManager.refresh(d);

        // aviso al asesor del pedido (si no fue el mismo quien la cargo)
        Pedido p = d.getPedido();
        Integer idAsesor = p.getAsesor().getUsuario().getIdUsuario();
        if (!idAsesor.equals(idUsuario)) {
            notificaciones.notificar(idAsesor, NotificacionService.MUESTRA_DISENO,
                    "Muestra lista · " + p.getNroHoja(),
                    ReglasComunes.nombre(d.getDisenador()) + " cargó la versión " + version + " del diseño " + d.getNroDiseno()
                            + " de " + p.getCliente().getNombre() + ". Coordina con el cliente para que la apruebe o pida cambios.",
                    "pedidos/" + p.getIdPedido());
        }
        return toResponse(d);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Disenos.Muestra> muestras(Integer idDiseno) {
        return muestraRepository.findByDiseno_IdDisenoOrderByVersionDesc(idDiseno).stream()
                .map(m -> new Disenos.Muestra(m.getVersion(), m.getArchivo().getIdArchivo(), m.getComentario(), m.getFecha(),
                        m.getSubidaPor() == null ? null : m.getSubidaPor().getNombre()))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Archivos.Contenido imagen(Integer idDiseno, Integer idArchivo) {
        boolean esDelDiseno = pautaImagenRepository.findByDiseno_IdDisenoOrderByIdPautaImagen(idDiseno).stream()
                .anyMatch(p -> p.getArchivo().getIdArchivo().equals(idArchivo))
                || muestraRepository.findByDiseno_IdDisenoOrderByVersionDesc(idDiseno).stream()
                .anyMatch(m -> m.getArchivo().getIdArchivo().equals(idArchivo));
        if (!esDelDiseno) {
            throw new RecursoNoEncontradoException("La imagen " + idArchivo + " no es de este diseño");
        }
        return archivoService.leer(idArchivo);
    }

    // ------------------------------------------------------------------ V21: control mensual

    @Override
    @Transactional(readOnly = true)
    public List<Disenos.ResumenMensual> resumenMensual(int anio) {
        return disenoRepository.resumenMensual(anio).stream()
                .map(f -> new Disenos.ResumenMensual(anio, ((Number) f[0]).intValue(), (String) f[1],
                        ((Number) f[2]).longValue(), ((Number) f[3]).longValue(), ((Number) f[4]).longValue(),
                        f[5] == null ? null : new BigDecimal(f[5].toString())))
                .toList();
    }

    // ------------------------------------------------------------------

    private void exigirSinAprobar(Diseno d, String accion) {
        if (d.getEstadoDiseno() == EstadoDiseno.APROBADO) {
            throw new ReglaDeNegocioException("El diseño " + d.getNroDiseno() + " ya está aprobado; no se puede " + accion);
        }
    }

    private Disenos.PautaImagen toPauta(DisenoPautaImagen p) {
        return new Disenos.PautaImagen(p.getIdPautaImagen(), p.getArchivo().getIdArchivo(), p.getArchivo().getNombreOriginal(),
                p.getFecha(), p.getSubidaPor() == null ? null : p.getSubidaPor().getNombre());
    }

    private Diseno obtener(Integer idDiseno) {
        return disenoRepository.findConRelacionesByIdDiseno(idDiseno)
                .orElseThrow(() -> new RecursoNoEncontradoException("Diseño no encontrado: " + idDiseno));
    }

    private void exigirPedidoEnCoordinacion(Diseno d) {
        EstadoPedido estado = d.getPedido().getEstadoPedido();
        if (estado != EstadoPedido.COORDINANDO_DISENO) {
            throw new ReglaDeNegocioException("El pedido " + d.getPedido().getNroHoja() + " esta '"
                    + estado.getValorBd() + "'; su diseño ya no se puede modificar");
        }
    }

    private void exigirEnProceso(Diseno d, String accion) {
        if (d.getEstadoDiseno() != EstadoDiseno.EN_PROCESO) {
            throw new ReglaDeNegocioException("Solo se puede " + accion + " un diseño en proceso (el "
                    + d.getNroDiseno() + " esta '" + d.getEstadoDiseno().getValorBd() + "')");
        }
    }

    private String siguienteNroDiseno() {
        String prefijo = "DIS-" + LocalDate.now(clock).getYear() + "-";
        return prefijo + String.format("%04d", disenoRepository.ultimoCorrelativo(prefijo + "%") + 1);
    }

    private DisenoResponse toResponse(Diseno d) {
        Pedido p = d.getPedido();
        return new DisenoResponse(
                d.getIdDiseno(), d.getNroDiseno(), p.getIdPedido(), p.getNroHoja(), p.getCliente().getNombre(),
                d.getDisenador().getIdEmpleado(), ReglasComunes.nombre(d.getDisenador()),
                d.getArchivoMuestraUrl(), d.getEstadoDiseno(), d.getFechaAsignacion(), d.getFechaTrabajo(),
                d.getFechaAprobacion(), d.getTiempoRespuestaHoras(), d.getRevisiones(), d.getObservacionesCliente(),
                p.getEstadoPedido(), d.getPautasTexto(),
                d.getArchivoMuestra() == null ? null : d.getArchivoMuestra().getIdArchivo(),
                d.getIdDiseno() == null ? 0 : muestraRepository.ultimaVersion(d.getIdDiseno()),
                d.getIdDiseno() == null ? 0 : pautaImagenRepository.countByDiseno_IdDiseno(d.getIdDiseno()));
    }
}
