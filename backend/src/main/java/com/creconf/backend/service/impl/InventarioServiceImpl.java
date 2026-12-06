package com.creconf.backend.service.impl;

import com.creconf.backend.dto.KardexResponse;
import com.creconf.backend.dto.MovimientoRequest;
import com.creconf.backend.dto.MovimientoResponse;
import com.creconf.backend.dto.RequerimientoInsumoResponse;
import com.creconf.backend.entity.*;
import com.creconf.backend.exception.RecursoNoEncontradoException;
import com.creconf.backend.exception.ReglaDeNegocioException;
import com.creconf.backend.repository.*;
import com.creconf.backend.service.InventarioService;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Validated
@RequiredArgsConstructor
@Transactional
public class InventarioServiceImpl implements InventarioService {

    /** Pedidos cuyo material todavia no se desconto (aun no empezo el Corte). */
    private static final Set<EstadoPedido> SIN_CORTAR = EnumSet.of(EstadoPedido.REGISTRADO,
            EstadoPedido.COORDINANDO_DISENO, EstadoPedido.DISENO_APROBADO, EstadoPedido.COORDINANDO_LISTA);

    private final MovimientoInventarioRepository movimientoRepository;
    private final InsumoRepository insumoRepository;
    private final UsuarioRepository usuarioRepository;
    private final PedidoRepository pedidoRepository;
    private final FichaTecnicaRepository fichaTecnicaRepository;
    private final EntityManager entityManager;

    @Override
    public MovimientoResponse registrarMovimiento(MovimientoRequest request) {
        Insumo insumo = obtenerInsumo(request.idInsumo());
        Usuario usuario = obtenerUsuario(request.idUsuario());
        if (request.tipo() == TipoMovimiento.SALIDA && request.cantidad().compareTo(insumo.getExistenciasActuales()) > 0) {
            throw stockInsuficiente(insumo, request.cantidad());
        }
        MovimientoInventario m = movimientoRepository.saveAndFlush(MovimientoInventario.builder()
                .insumo(insumo)
                .usuarioSolicitante(usuario)
                .tipo(request.tipo())
                .cantidad(request.cantidad())
                .observaciones(request.observaciones().trim())
                .build());
        entityManager.refresh(insumo);
        return toResponse(m, insumo.getExistenciasActuales());
    }

    @Override
    @Transactional(readOnly = true)
    public KardexResponse kardex(Integer idInsumo) {
        Insumo insumo = obtenerInsumo(idInsumo);
        List<MovimientoInventario> movs =
                movimientoRepository.findByInsumo_IdInsumoOrderByFechaHoraDescIdMovimientoDesc(idInsumo);

        // Saldo hacia atras desde las existencias actuales: siempre cuadra con el stock real.
        List<MovimientoResponse> filas = new ArrayList<>();
        BigDecimal saldo = insumo.getExistenciasActuales();
        for (MovimientoInventario m : movs) {
            filas.add(toResponse(m, saldo));
            saldo = m.getTipo() == TipoMovimiento.ENTRADA ? saldo.subtract(m.getCantidad()) : saldo.add(m.getCantidad());
        }
        return new KardexResponse(insumo.getIdInsumo(), insumo.getCodigoSku(), insumo.getNombre(),
                insumo.getUnidadMedida(), insumo.getExistenciasActuales(), insumo.getStockMinimo(), filas);
    }

    @Override
    @Transactional(readOnly = true)
    public List<RequerimientoInsumoResponse> requerimientosDePedido(Integer idPedido) {
        if (!pedidoRepository.existsById(idPedido)) {
            throw new RecursoNoEncontradoException("Pedido no encontrado: " + idPedido);
        }
        return comparar(requerimientos(List.of(idPedido)), false);
    }

    @Override
    @Transactional(readOnly = true)
    public List<RequerimientoInsumoResponse> necesidadesDeCompra() {
        List<Integer> pendientes = pedidoRepository.idsPorEstados(SIN_CORTAR);
        Map<Integer, BigDecimal> req = pendientes.isEmpty() ? new LinkedHashMap<>() : requerimientos(pendientes);
        // tambien los insumos ya bajo su minimo, aunque ningun pedido los pida
        insumoRepository.findConAlerta().forEach(i -> req.putIfAbsent(i.getIdInsumo(), BigDecimal.ZERO));
        return comparar(req, true).stream()
                .filter(r -> r.sugerenciaCompra().signum() > 0)
                .sorted(Comparator.comparing(RequerimientoInsumoResponse::faltante).reversed()
                        .thenComparing(RequerimientoInsumoResponse::sugerenciaCompra, Comparator.reverseOrder()))
                .toList();
    }

    @Override
    public List<MovimientoResponse> consumirParaProduccion(Integer idPedido, Integer idUsuario) {
        Pedido pedido = pedidoRepository.findById(idPedido)
                .orElseThrow(() -> new RecursoNoEncontradoException("Pedido no encontrado: " + idPedido));
        if (movimientoRepository.existsByPedido_IdPedido(idPedido)) {
            throw new ReglaDeNegocioException("El material del pedido " + pedido.getNroHoja() + " ya fue descontado");
        }
        Usuario usuario = obtenerUsuario(idUsuario);
        Map<Integer, BigDecimal> req = requerimientos(List.of(idPedido));
        if (req.isEmpty()) {
            return List.of(); // productos sin ficha tecnica: no hay nada que descontar
        }
        Map<Integer, Insumo> insumos = insumoRepository.findAllById(req.keySet()).stream()
                .collect(Collectors.toMap(Insumo::getIdInsumo, Function.identity()));

        List<String> faltantes = new ArrayList<>();
        req.forEach((id, cantidad) -> {
            Insumo i = insumos.get(id);
            BigDecimal falta = cantidad.subtract(i.getExistenciasActuales());
            if (falta.signum() > 0) {
                faltantes.add(i.getNombre() + " (faltan " + falta + " " + i.getUnidadMedida()
                        + ": se necesitan " + cantidad + ", hay " + i.getExistenciasActuales() + ")");
            }
        });
        if (!faltantes.isEmpty()) {
            throw new ReglaDeNegocioException("No alcanza el material para cortar el pedido " + pedido.getNroHoja()
                    + ": " + String.join("; ", faltantes));
        }

        List<MovimientoInventario> salidas = req.entrySet().stream()
                .map(e -> MovimientoInventario.builder()
                        .insumo(insumos.get(e.getKey()))
                        .usuarioSolicitante(usuario)
                        .tipo(TipoMovimiento.SALIDA)
                        .cantidad(e.getValue())
                        .observaciones("Consumo de produccion - pedido " + pedido.getNroHoja())
                        .pedido(pedido)
                        .build())
                .toList();
        movimientoRepository.saveAllAndFlush(salidas);

        List<MovimientoResponse> resultado = new ArrayList<>();
        for (MovimientoInventario m : salidas) {
            entityManager.refresh(m.getInsumo());
            resultado.add(toResponse(m, m.getInsumo().getExistenciasActuales()));
        }
        return resultado;
    }

    // ------------------------------------------------------------------

    private Map<Integer, BigDecimal> requerimientos(Collection<Integer> idsPedido) {
        Map<Integer, BigDecimal> req = new LinkedHashMap<>();
        fichaTecnicaRepository.requerimientosDe(idsPedido)
                .forEach(r -> req.put(r.getIdInsumo(), r.getCantidad().setScale(2, java.math.RoundingMode.HALF_UP)));
        return req;
    }

    private List<RequerimientoInsumoResponse> comparar(Map<Integer, BigDecimal> req, boolean conColchon) {
        Map<Integer, Insumo> insumos = insumoRepository.findAllById(req.keySet()).stream()
                .collect(Collectors.toMap(Insumo::getIdInsumo, Function.identity()));
        List<RequerimientoInsumoResponse> filas = new ArrayList<>();
        req.forEach((id, requerido) -> {
            Insumo i = insumos.get(id);
            BigDecimal disponible = i.getExistenciasActuales();
            BigDecimal faltante = requerido.subtract(disponible).max(BigDecimal.ZERO);
            BigDecimal sugerencia = requerido.add(conColchon ? i.getStockMinimo() : BigDecimal.ZERO)
                    .subtract(disponible).max(BigDecimal.ZERO);
            filas.add(new RequerimientoInsumoResponse(i.getIdInsumo(), i.getCodigoSku(), i.getNombre(),
                    i.getUnidadMedida(), requerido, disponible, faltante, i.getStockMinimo(), sugerencia));
        });
        return filas;
    }

    private Insumo obtenerInsumo(Integer id) {
        return insumoRepository.findById(id).orElseThrow(() -> new RecursoNoEncontradoException("Insumo no encontrado: " + id));
    }

    private Usuario obtenerUsuario(Integer id) {
        return usuarioRepository.findById(id).orElseThrow(() -> new RecursoNoEncontradoException("Usuario no encontrado: " + id));
    }

    private static ReglaDeNegocioException stockInsuficiente(Insumo i, BigDecimal pedido) {
        return new ReglaDeNegocioException("Stock insuficiente de " + i.getNombre() + ": hay "
                + i.getExistenciasActuales() + " " + i.getUnidadMedida() + ", se pidieron " + pedido);
    }

    private MovimientoResponse toResponse(MovimientoInventario m, BigDecimal saldo) {
        return new MovimientoResponse(
                m.getIdMovimiento(), m.getInsumo().getIdInsumo(), m.getInsumo().getNombre(), m.getTipo(),
                m.getCantidad(), saldo, m.getObservaciones(), m.getFechaHora(),
                m.getUsuarioSolicitante().getNombre(),
                m.getCompra() == null ? null : m.getCompra().getIdCompra(),
                m.getPedido() == null ? null : m.getPedido().getNroHoja());
    }
}
