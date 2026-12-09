package com.creconf.backend.service.impl;

import com.creconf.backend.dto.CompraRequest;
import com.creconf.backend.dto.CompraResponse;
import com.creconf.backend.dto.DetalleCompraRequest;
import com.creconf.backend.dto.DetalleCompraResponse;
import com.creconf.backend.dto.HistorialCompras;
import com.creconf.backend.entity.*;
import com.creconf.backend.exception.RecursoNoEncontradoException;
import com.creconf.backend.exception.ReglaDeNegocioException;
import com.creconf.backend.repository.*;
import com.creconf.backend.service.CompraService;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.creconf.backend.service.impl.ReglasComunes.limpiar;

@Service
@Validated
@RequiredArgsConstructor
@Transactional
public class CompraServiceImpl implements CompraService {

    private final CompraRepository compraRepository;
    private final ProveedorRepository proveedorRepository;
    private final UsuarioRepository usuarioRepository;
    private final InsumoRepository insumoRepository;
    private final MovimientoInventarioRepository movimientoRepository;
    private final EntityManager entityManager;
    private final Clock clock;

    @Override
    public CompraResponse registrar(CompraRequest request) {
        Proveedor proveedor = proveedorRepository.findById(request.idProveedor())
                .orElseThrow(() -> new RecursoNoEncontradoException("Proveedor no encontrado: " + request.idProveedor()));
        if (!Boolean.TRUE.equals(proveedor.getHabilitado())) {
            throw new ReglaDeNegocioException("El proveedor " + proveedor.getNombre() + " esta deshabilitado");
        }
        Usuario usuario = usuarioRepository.findById(request.idUsuarioRegistra())
                .orElseThrow(() -> new RecursoNoEncontradoException("Usuario no encontrado: " + request.idUsuarioRegistra()));

        String moneda = request.moneda() == null ? Compra.MONEDA_LOCAL : request.moneda();
        BigDecimal tipoCambio;
        if (Compra.MONEDA_LOCAL.equals(moneda)) {
            tipoCambio = BigDecimal.ONE;
        } else if (request.tipoCambio() == null) {
            throw new ReglaDeNegocioException("Una compra en " + moneda + " necesita el tipo de cambio a bolivianos");
        } else {
            tipoCambio = request.tipoCambio();
        }

        Map<Integer, Insumo> insumos = cargarInsumos(request.detalles());

        Compra compra = Compra.builder()
                .proveedor(proveedor)
                .registradoPor(usuario)
                .moneda(moneda)
                .tipoCambio(tipoCambio)
                .referenciaFactura(limpiar(request.referenciaFactura()))
                .build();
        for (DetalleCompraRequest d : request.detalles()) {
            compra.agregarDetalle(DetalleCompra.builder()
                    .insumo(insumos.get(d.idInsumo()))
                    .cantidad(d.cantidad().setScale(2, RoundingMode.HALF_UP))
                    .costoUnitario(d.costoUnitario().setScale(2, RoundingMode.HALF_UP))
                    .build());
        }
        compraRepository.saveAndFlush(compra);

        // Ingreso al inventario en la misma transaccion: si algo falla, no queda
        // una compra registrada sin su mercaderia (ni al reves).
        List<MovimientoInventario> entradas = compra.getDetalles().stream()
                .map(d -> MovimientoInventario.builder()
                        .insumo(d.getInsumo())
                        .usuarioSolicitante(usuario)
                        .tipo(TipoMovimiento.ENTRADA)
                        .cantidad(d.getCantidad())
                        .observaciones("Compra #" + compra.getIdCompra() + " - " + proveedor.getNombre())
                        .compra(compra)
                        .build())
                .toList();
        movimientoRepository.saveAllAndFlush(entradas);

        entityManager.refresh(compra); // total calculado por la BD
        insumos.values().forEach(entityManager::refresh); // existencias actualizadas por la BD
        return toResponse(compra, true);
    }

    private Map<Integer, Insumo> cargarInsumos(List<DetalleCompraRequest> detalles) {
        Set<Integer> ids = new HashSet<>();
        for (DetalleCompraRequest d : detalles) {
            if (!ids.add(d.idInsumo())) {
                throw new ReglaDeNegocioException("El insumo " + d.idInsumo()
                        + " aparece en mas de una linea; junta las cantidades en una sola");
            }
        }
        Map<Integer, Insumo> insumos = insumoRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(Insumo::getIdInsumo, Function.identity()));
        for (Integer id : ids) {
            if (!insumos.containsKey(id)) {
                throw new RecursoNoEncontradoException("Insumo no encontrado: " + id);
            }
        }
        return insumos;
    }

    @Override
    @Transactional(readOnly = true)
    public CompraResponse buscarPorId(Integer idCompra) {
        return toResponse(compraRepository.findConDetallesByIdCompra(idCompra)
                .orElseThrow(() -> new RecursoNoEncontradoException("Compra no encontrada: " + idCompra)), true);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<CompraResponse> listar(Pageable pageable) {
        return compraRepository.findAllByOrderByFechaCompraDesc(pageable).map(c -> toResponse(c, false));
    }

    @Override
    @Transactional(readOnly = true)
    public Page<CompraResponse> listarPorProveedor(Integer idProveedor, Pageable pageable) {
        return compraRepository.findByProveedor_IdProveedorOrderByFechaCompraDesc(idProveedor, pageable)
                .map(c -> toResponse(c, false));
    }

    @Override
    @Transactional(readOnly = true)
    public HistorialCompras historialPorProveedor(Integer idProveedor, LocalDate desde, LocalDate hasta) {
        Proveedor proveedor = proveedorRepository.findById(idProveedor)
                .orElseThrow(() -> new RecursoNoEncontradoException("Proveedor no encontrado: " + idProveedor));
        if (hasta.isBefore(desde)) {
            throw new ReglaDeNegocioException("La fecha final no puede ser anterior a la inicial");
        }
        var zona = clock.getZone();
        List<CompraResponse> compras = compraRepository.delProveedorEntre(idProveedor,
                        desde.atStartOfDay(zona).toOffsetDateTime(), hasta.plusDays(1).atStartOfDay(zona).toOffsetDateTime())
                .stream().map(c -> toResponse(c, true)).toList();
        BigDecimal total = compras.stream().map(CompraResponse::totalEnBolivianos)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return new HistorialCompras(idProveedor, proveedor.getNombre(), desde, hasta, compras, total);
    }

    private CompraResponse toResponse(Compra c, boolean conDetalles) {
        List<DetalleCompraResponse> detalles = !conDetalles ? List.of() : c.getDetalles().stream()
                .map(d -> new DetalleCompraResponse(d.getIdDetalleCompra(), d.getInsumo().getIdInsumo(),
                        d.getInsumo().getCodigoSku(), d.getInsumo().getNombre(), d.getInsumo().getUnidadMedida(),
                        d.getCantidad(), d.getCostoUnitario(), d.getSubtotal()))
                .toList();
        return new CompraResponse(
                c.getIdCompra(), c.getProveedor().getIdProveedor(), c.getProveedor().getNombre(),
                c.getRegistradoPor().getIdUsuario(), c.getRegistradoPor().getNombre(),
                c.getFechaCompra(), c.getTotalCompra(), c.getMoneda(), c.getTipoCambio(),
                c.getTotalCompra().multiply(c.getTipoCambio()).setScale(2, RoundingMode.HALF_UP),
                c.getReferenciaFactura(), detalles);
    }
}
