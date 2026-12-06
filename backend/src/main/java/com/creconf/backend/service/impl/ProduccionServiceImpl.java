package com.creconf.backend.service.impl;

import com.creconf.backend.dto.AvanceProduccionResponse;
import com.creconf.backend.dto.EtapaResponse;
import com.creconf.backend.dto.IniciarEtapaRequest;
import com.creconf.backend.entity.*;
import com.creconf.backend.exception.RecursoNoEncontradoException;
import com.creconf.backend.exception.ReglaDeNegocioException;
import com.creconf.backend.repository.EmpleadoRepository;
import com.creconf.backend.repository.PedidoRepository;
import com.creconf.backend.repository.ReposicionRepository;
import com.creconf.backend.repository.SeguimientoProduccionRepository;
import com.creconf.backend.service.InventarioService;
import com.creconf.backend.service.ProduccionService;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

import static com.creconf.backend.service.impl.ReglasComunes.empleadoActivoDeArea;
import static com.creconf.backend.service.impl.ReglasComunes.limpiar;

@Service
@Validated
@RequiredArgsConstructor
@Transactional
public class ProduccionServiceImpl implements ProduccionService {

    static final Set<EstadoReposicion> REPOSICION_ABIERTA =
            EnumSet.of(EstadoReposicion.PENDIENTE, EstadoReposicion.EN_PROCESO, EstadoReposicion.REHECHO);

    private final SeguimientoProduccionRepository seguimientoRepository;
    private final PedidoRepository pedidoRepository;
    private final EmpleadoRepository empleadoRepository;
    private final ReposicionRepository reposicionRepository;
    private final com.creconf.backend.repository.ListaConfirmadaRepository listaRepository;
    private final com.creconf.backend.repository.PedidoAreaRepository pasoRepository;
    private final InventarioService inventarioService;
    private final EntityManager entityManager;

    @Override
    public EtapaResponse iniciarEtapa(IniciarEtapaRequest request) {
        Pedido pedido = pedidoRepository.findById(request.idPedido())
                .orElseThrow(() -> new RecursoNoEncontradoException("Pedido no encontrado: " + request.idPedido()));
        Empleado responsable = empleadoActivoDeArea(empleadoRepository, request.idResponsable(),
                Set.of(Areas.PRODUCCION), "responsable de una etapa de produccion");
        EtapaProduccion etapa = request.etapa();
        Integer idPedido = pedido.getIdPedido();
        if (pasoRepository.existsByPedido_IdPedido(idPedido)) {
            throw new ReglaDeNegocioException("El pedido " + pedido.getNroHoja()
                    + " se trabaja con el flujo de áreas: registra su entrada y salida en el tablero del taller");
        }

        // Primero lo mas especifico: si la etapa ya se hizo o esta en curso, ese es el motivo real.
        if (seguimientoRepository.existsByPedido_IdPedidoAndEtapaAndEstadoEtapa(idPedido, etapa, EstadoEtapa.COMPLETADO)) {
            throw new ReglaDeNegocioException("La etapa " + etapa.getValorBd() + " del pedido " + pedido.getNroHoja()
                    + " ya esta completada; las prendas a rehacer se registran como reposicion");
        }
        if (seguimientoRepository.existsByPedido_IdPedidoAndEtapaAndEstadoEtapa(idPedido, etapa, EstadoEtapa.EN_PROCESO)) {
            throw new ReglaDeNegocioException("La etapa " + etapa.getValorBd() + " del pedido " + pedido.getNroHoja()
                    + " ya esta en curso");
        }

        if (etapa.esPrimera()) {
            if (pedido.getEstadoPedido() != EstadoPedido.COORDINANDO_LISTA) {
                throw new ReglaDeNegocioException("El Corte del pedido " + pedido.getNroHoja()
                        + " solo empieza con la lista coordinada (el pedido esta '" + pedido.getEstadoPedido().getValorBd() + "')");
            }
            if (!listaRepository.existsByPedido_IdPedido(idPedido)) {
                throw new ReglaDeNegocioException("El Corte del pedido " + pedido.getNroHoja()
                        + " necesita la lista confirmada (tallas por molde); el coordinador la carga en «Listas»");
            }
            if (!pedido.tieneAnticipoParaProduccion()) {
                throw new ReglaDeNegocioException("El pedido " + pedido.getNroHoja()
                        + " necesita al menos 50% de anticipo verificado para entrar a produccion (pagado: "
                        + pedido.getPorcentajePagado() + "%)");
            }
            // Al cortar se usa la tela: se descuenta el material segun la ficha
            // tecnica. Si no alcanza, el Corte no empieza y se dice que falta.
            inventarioService.consumirParaProduccion(idPedido, responsable.getUsuario().getIdUsuario());
            pedido.setEstadoPedido(EstadoPedido.EN_PRODUCCION);
        } else {
            if (pedido.getEstadoPedido() != EstadoPedido.EN_PRODUCCION) {
                throw new ReglaDeNegocioException("El pedido " + pedido.getNroHoja() + " no esta en produccion (esta '"
                        + pedido.getEstadoPedido().getValorBd() + "')");
            }
            EtapaProduccion anterior = etapa.anterior();
            if (!seguimientoRepository.existsByPedido_IdPedidoAndEtapaAndEstadoEtapa(idPedido, anterior, EstadoEtapa.COMPLETADO)) {
                throw new ReglaDeNegocioException("No se puede iniciar " + etapa.getValorBd() + " del pedido "
                        + pedido.getNroHoja() + ": primero hay que completar " + anterior.getValorBd());
            }
        }

        SeguimientoProduccion s = SeguimientoProduccion.builder()
                .pedido(pedido)
                .etapa(etapa)
                .responsable(responsable)
                .observaciones(limpiar(request.observaciones()))
                .build();
        seguimientoRepository.saveAndFlush(s);
        pedidoRepository.saveAndFlush(pedido);
        return toResponse(s);
    }

    @Override
    public EtapaResponse completarEtapa(Integer idSeguimiento, String observaciones) {
        SeguimientoProduccion s = seguimientoRepository.findConRelacionesByIdSeguimiento(idSeguimiento)
                .orElseThrow(() -> new RecursoNoEncontradoException("Etapa de produccion no encontrada: " + idSeguimiento));
        if (s.getEstadoEtapa() == EstadoEtapa.COMPLETADO) {
            throw new ReglaDeNegocioException("La etapa " + s.getEtapa().getValorBd() + " ya estaba completada");
        }
        if (s.getEtapa() == EtapaProduccion.TERMINADO) {
            long abiertas = reposicionRepository.countByPedido_IdPedidoAndEstadoIn(
                    s.getPedido().getIdPedido(), REPOSICION_ABIERTA);
            if (abiertas > 0) {
                throw new ReglaDeNegocioException("El pedido " + s.getPedido().getNroHoja() + " tiene " + abiertas
                        + " reposicion(es) sin cerrar; resuelvelas antes de darlo por terminado");
            }
        }

        s.setEstadoEtapa(EstadoEtapa.COMPLETADO);
        String obs = limpiar(observaciones);
        if (obs != null) {
            s.setObservaciones(s.getObservaciones() == null ? obs : s.getObservaciones() + "\n" + obs);
        }
        seguimientoRepository.saveAndFlush(s);   // la BD calcula fecha_fin y horas_reales
        entityManager.refresh(s.getPedido());     // y, si era la ultima, pasa el pedido a 'Listo para Despacho'
        return toResponse(s);
    }

    @Override
    @Transactional(readOnly = true)
    public AvanceProduccionResponse avance(Integer idPedido) {
        Pedido pedido = pedidoRepository.findById(idPedido)
                .orElseThrow(() -> new RecursoNoEncontradoException("Pedido no encontrado: " + idPedido));
        List<SeguimientoProduccion> registros = seguimientoRepository.findByPedido_IdPedidoOrderByFechaInicioAsc(idPedido);

        Set<EtapaProduccion> completas = EnumSet.noneOf(EtapaProduccion.class);
        EtapaProduccion enCurso = null;
        BigDecimal horas = BigDecimal.ZERO;
        for (SeguimientoProduccion s : registros) {
            if (s.getEstadoEtapa() == EstadoEtapa.COMPLETADO) {
                completas.add(s.getEtapa());
                if (s.getHorasReales() != null) {
                    horas = horas.add(s.getHorasReales());
                }
            } else {
                enCurso = s.getEtapa();
            }
        }

        EtapaProduccion siguiente = null;
        if (enCurso == null && (pedido.getEstadoPedido() == EstadoPedido.EN_PRODUCCION
                || pedido.getEstadoPedido() == EstadoPedido.COORDINANDO_LISTA)) {
            siguiente = Arrays.stream(EtapaProduccion.values()).filter(e -> !completas.contains(e)).findFirst().orElse(null);
        }

        int total = EtapaProduccion.total();
        BigDecimal porcentaje = BigDecimal.valueOf(completas.size() * 100L)
                .divide(BigDecimal.valueOf(total), 2, RoundingMode.HALF_UP);

        List<EtapaResponse> etapas = registros.stream()
                .sorted(Comparator.comparing(SeguimientoProduccion::getEtapa).thenComparing(SeguimientoProduccion::getFechaInicio))
                .map(this::toResponse).toList();

        return new AvanceProduccionResponse(
                pedido.getIdPedido(), pedido.getNroHoja(), pedido.getCliente().getNombre(), pedido.getEstadoPedido(),
                pedido.getFechaEntregaEstimada(), completas.size(), total, porcentaje, enCurso, siguiente, horas,
                reposicionRepository.countByPedido_IdPedidoAndEstadoIn(idPedido, REPOSICION_ABIERTA), etapas);
    }

    @Override
    @Transactional(readOnly = true)
    public List<EtapaResponse> etapasEnCurso() {
        return seguimientoRepository.findByEstadoEtapaOrderByFechaInicioAsc(EstadoEtapa.EN_PROCESO)
                .stream().map(this::toResponse).toList();
    }

    private EtapaResponse toResponse(SeguimientoProduccion s) {
        Pedido p = s.getPedido();
        return new EtapaResponse(
                s.getIdSeguimiento(), p.getIdPedido(), p.getNroHoja(), s.getEtapa(), s.getEstadoEtapa(),
                s.getResponsable().getIdEmpleado(), ReglasComunes.nombre(s.getResponsable()),
                s.getFechaInicio(), s.getFechaFin(), s.getHorasReales(), s.getObservaciones(), p.getEstadoPedido());
    }
}
