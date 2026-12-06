package com.creconf.backend.service.impl;

import com.creconf.backend.dto.EmitirFacturaRequest;
import com.creconf.backend.dto.FacturaResponse;
import com.creconf.backend.entity.*;
import com.creconf.backend.exception.DuplicadoException;
import com.creconf.backend.exception.RecursoNoEncontradoException;
import com.creconf.backend.exception.ReglaDeNegocioException;
import com.creconf.backend.repository.FacturaRepository;
import com.creconf.backend.repository.PedidoRepository;
import com.creconf.backend.service.FacturaService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.util.StringUtils;

@Service
@Validated
@RequiredArgsConstructor
@Transactional
public class FacturaServiceImpl implements FacturaService {

    private final FacturaRepository facturaRepository;
    private final PedidoRepository pedidoRepository;
    private final Clock clock;

    @Override
    public FacturaResponse emitir(EmitirFacturaRequest r) {
        Pedido pedido = pedidoRepository.findById(r.idPedido())
                .orElseThrow(() -> new RecursoNoEncontradoException("Pedido no encontrado: " + r.idPedido()));
        if (pedido.getEstadoPedido() == EstadoPedido.CANCELADO) {
            throw new ReglaDeNegocioException("El pedido " + pedido.getNroHoja() + " esta cancelado; no se factura");
        }
        if (pedido.getEstadoPago() != EstadoPago.PAGADO_TOTAL) {
            throw new ReglaDeNegocioException("El pedido " + pedido.getNroHoja() + " se factura pagado en su totalidad (falta "
                    + pedido.getSaldoPendiente() + " Bs)");
        }
        if (facturaRepository.existsByPedido_IdPedidoAndEstado(pedido.getIdPedido(), EstadoFactura.EMITIDA)) {
            throw new DuplicadoException("El pedido " + pedido.getNroHoja()
                    + " ya tiene una factura emitida; anulala primero si hay que corregirla");
        }

        String prefijo = "FAC-" + LocalDate.now(clock).getYear() + "-";
        Factura f = Factura.builder()
                .pedido(pedido)
                .nroFactura(prefijo + String.format("%04d", facturaRepository.ultimoCorrelativo(prefijo + "%") + 1))
                .cuf("CUF-SIM-" + UUID.randomUUID().toString().replace("-", "").toUpperCase(Locale.ROOT))
                .nitRazonSocial(r.nitCi().trim() + " - " + r.razonSocial().trim())
                .montoTotal(pedido.getTotalPedido())
                .descripcion(StringUtils.hasText(r.descripcion()) ? r.descripcion().trim()
                        : "Confección de uniformes deportivos según pedido " + pedido.getNroHoja())
                .moneda(pedido.getMoneda())
                .build();
        return toResponse(facturaRepository.saveAndFlush(f));
    }

    @Override
    public FacturaResponse anular(Integer idFactura, String motivo) {
        Factura f = facturaRepository.findById(idFactura)
                .orElseThrow(() -> new RecursoNoEncontradoException("Factura no encontrada: " + idFactura));
        if (f.getEstado() == EstadoFactura.ANULADA) {
            throw new ReglaDeNegocioException("La factura " + f.getNroFactura() + " ya estaba anulada");
        }
        f.setEstado(EstadoFactura.ANULADA);
        f.setMotivoAnulacion(motivo.trim());
        f.setFechaAnulacion(OffsetDateTime.now(clock));
        return toResponse(facturaRepository.saveAndFlush(f));
    }

    @Override
    @Transactional(readOnly = true)
    public List<FacturaResponse> listarPorPedido(Integer idPedido) {
        return facturaRepository.findByPedido_IdPedidoOrderByIdFacturaDesc(idPedido).stream().map(this::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Page<FacturaResponse> listar(Pageable pageable) {
        return facturaRepository.findAllByOrderByIdFacturaDesc(pageable).map(this::toResponse);
    }

    private FacturaResponse toResponse(Factura f) {
        return new FacturaResponse(f.getIdFactura(), f.getPedido().getIdPedido(), f.getPedido().getNroHoja(),
                f.getNroFactura(), f.getCuf(), f.getNitRazonSocial(), f.getMontoTotal(), f.getMoneda(),
                f.getFechaEmision(), f.getEstado(), f.getMotivoAnulacion(), f.getFechaAnulacion(), f.getDescripcion());
    }
}
