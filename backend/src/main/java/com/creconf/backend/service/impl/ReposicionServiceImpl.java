package com.creconf.backend.service.impl;

import com.creconf.backend.dto.ReposicionRequest;
import com.creconf.backend.dto.ReposicionResponse;
import com.creconf.backend.entity.*;
import com.creconf.backend.exception.RecursoNoEncontradoException;
import com.creconf.backend.exception.ReglaDeNegocioException;
import com.creconf.backend.repository.EmpleadoRepository;
import com.creconf.backend.repository.PedidoRepository;
import com.creconf.backend.repository.ProductoRepository;
import com.creconf.backend.repository.ReposicionRepository;
import com.creconf.backend.service.ReposicionService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import static com.creconf.backend.service.impl.ReglasComunes.limpiar;

@Service
@Validated
@RequiredArgsConstructor
@Transactional
public class ReposicionServiceImpl implements ReposicionService {

    /** Las fallas se detectan mientras se produce o en el control final antes de entregar. */
    private static final Set<EstadoPedido> ESTADOS_CON_REPOSICION =
            EnumSet.of(EstadoPedido.EN_PRODUCCION, EstadoPedido.LISTO_PARA_DESPACHO);

    private final ReposicionRepository reposicionRepository;
    private final PedidoRepository pedidoRepository;
    private final ProductoRepository productoRepository;
    private final EmpleadoRepository empleadoRepository;

    @Override
    public ReposicionResponse registrar(ReposicionRequest request) {
        Pedido pedido = pedidoRepository.findById(request.idPedido())
                .orElseThrow(() -> new RecursoNoEncontradoException("Pedido no encontrado: " + request.idPedido()));
        if (!ESTADOS_CON_REPOSICION.contains(pedido.getEstadoPedido())) {
            throw new ReglaDeNegocioException("Solo se registran fallas de pedidos en produccion o listos para despacho (el "
                    + pedido.getNroHoja() + " esta '" + pedido.getEstadoPedido().getValorBd() + "')");
        }
        Producto producto = productoRepository.findById(request.idProducto())
                .orElseThrow(() -> new RecursoNoEncontradoException("Producto no encontrado: " + request.idProducto()));
        long prendas = reposicionRepository.prendasDelProductoEnPedido(pedido.getIdPedido(), producto.getIdProducto());
        if (prendas == 0) {
            throw new ReglaDeNegocioException("El pedido " + pedido.getNroHoja() + " no incluye " + producto.getNombre());
        }
        if (request.cantidad() > prendas) {
            throw new ReglaDeNegocioException("Se reportan " + request.cantidad() + " prendas de " + producto.getNombre()
                    + " con falla, pero el pedido solo tiene " + prendas);
        }
        Empleado reporta = empleadoRepository.findById(request.idEmpleadoReporta())
                .orElseThrow(() -> new RecursoNoEncontradoException("Empleado no encontrado: " + request.idEmpleadoReporta()));

        Reposicion r = Reposicion.builder()
                .pedido(pedido)
                .producto(producto)
                .empleadoReporta(reporta)
                .areaResponsable(request.areaResponsable().trim())
                .etapaFalla(request.etapaFalla().trim())
                .cantidad(request.cantidad())
                .detalleFallo(request.detalleFallo().trim())
                .fotoEvidenciaUrl(limpiar(request.fotoEvidenciaUrl()))
                .costoEstimado(request.costoEstimado() == null ? BigDecimal.ZERO
                        : request.costoEstimado().setScale(2, RoundingMode.HALF_UP))
                .moneda(pedido.getMoneda())
                .build();
        return toResponse(reposicionRepository.saveAndFlush(r));
    }

    @Override
    public ReposicionResponse cambiarEstado(Integer idReposicion, EstadoReposicion nuevoEstado) {
        Reposicion r = reposicionRepository.findById(idReposicion)
                .orElseThrow(() -> new RecursoNoEncontradoException("Reposicion no encontrada: " + idReposicion));
        if (!r.getEstado().puedePasarA(nuevoEstado)) {
            throw new ReglaDeNegocioException("Una reposicion '" + r.getEstado().getValorBd()
                    + "' no puede pasar a '" + nuevoEstado.getValorBd() + "'");
        }
        r.setEstado(nuevoEstado);
        return toResponse(reposicionRepository.saveAndFlush(r));
    }

    @Override
    @Transactional(readOnly = true)
    public List<ReposicionResponse> listarPorPedido(Integer idPedido) {
        return reposicionRepository.findByPedido_IdPedidoOrderByFechaReporteDesc(idPedido).stream().map(this::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ReposicionResponse> listarAbiertas() {
        return reposicionRepository.findByEstadoInOrderByFechaReporteAsc(ProduccionServiceImpl.REPOSICION_ABIERTA)
                .stream().map(this::toResponse).toList();
    }

    private ReposicionResponse toResponse(Reposicion r) {
        return new ReposicionResponse(
                r.getIdReposicion(), r.getPedido().getIdPedido(), r.getPedido().getNroHoja(),
                r.getProducto().getIdProducto(), r.getProducto().getNombre(),
                r.getEmpleadoReporta().getIdEmpleado(), ReglasComunes.nombre(r.getEmpleadoReporta()),
                r.getAreaResponsable(), r.getEtapaFalla(), r.getCantidad(), r.getDetalleFallo(), r.getFotoEvidenciaUrl(),
                r.getCostoEstimado(), r.getMoneda(), r.getEstado(), r.getFechaReporte());
    }
}
