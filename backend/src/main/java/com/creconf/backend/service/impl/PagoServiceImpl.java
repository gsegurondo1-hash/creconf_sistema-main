package com.creconf.backend.service.impl;

import com.creconf.backend.dto.Archivos;
import com.creconf.backend.dto.PagoRequest;
import com.creconf.backend.dto.PagoResponse;
import com.creconf.backend.entity.Archivo;
import com.creconf.backend.entity.EstadoConfirmacionPago;
import com.creconf.backend.entity.EstadoPedido;
import com.creconf.backend.entity.Pago;
import com.creconf.backend.entity.Pedido;
import com.creconf.backend.entity.TipoPago;
import com.creconf.backend.entity.Usuario;
import com.creconf.backend.repository.UsuarioRepository;
import com.creconf.backend.seguridad.Roles;
import com.creconf.backend.exception.DuplicadoException;
import com.creconf.backend.exception.RecursoNoEncontradoException;
import com.creconf.backend.exception.ReglaDeNegocioException;
import com.creconf.backend.repository.PagoRepository;
import com.creconf.backend.repository.PedidoRepository;
import com.creconf.backend.service.ArchivoService;
import com.creconf.backend.service.PagoService;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

@Service
@Validated
@RequiredArgsConstructor
@Transactional
public class PagoServiceImpl implements PagoService {

    private final PagoRepository pagoRepository;
    private final PedidoRepository pedidoRepository;
    private final EntityManager entityManager;
    private final ArchivoService archivoService;
    private final UsuarioRepository usuarioRepository;
    private final Clock clock;

    /** V28: desde aqui un pago ya verificado no se rechaza (la tela ya se corto). */
    private static final Set<EstadoPedido> YA_EN_PRODUCCION = EnumSet.of(
            EstadoPedido.EN_PRODUCCION, EstadoPedido.LISTO_PARA_DESPACHO, EstadoPedido.ENTREGADO);

    @Override
    public PagoResponse registrar(PagoRequest request) {
        return registrar(request, null, null);
    }

    @Override
    @Transactional(readOnly = true)
    public TipoPago tipoSugerido(Integer idPedido, BigDecimal monto) {
        Pedido pedido = pedidoRepository.findById(idPedido)
                .orElseThrow(() -> new RecursoNoEncontradoException("Pedido no encontrado: " + idPedido));
        if (pedido.esProspecto()) {
            return TipoPago.ANTICIPO_DISENO;
        }
        BigDecimal enVerificacion = pagoRepository.sumarPorPedidoYEstado(idPedido, EstadoConfirmacionPago.PENDIENTE);
        return sugerir(pedido.getMontoAnticipo().add(enVerificacion), monto.setScale(2, RoundingMode.HALF_UP),
                pedido.getTotalPedido());
    }

    @Override
    @Transactional(readOnly = true)
    public Archivos.Contenido comprobante(Integer idPago) {
        Pago pago = obtener(idPago);
        if (pago.getArchivoComprobante() == null) {
            throw new RecursoNoEncontradoException("El pago " + idPago + " no tiene imagen de comprobante");
        }
        return archivoService.leer(pago.getArchivoComprobante().getIdArchivo());
    }

    /**
     * Tipo que corresponde segun lo ya pagado (verificado + en verificacion) antes de este pago,
     * lo pagado despues y el total del pedido.
     */
    static TipoPago sugerir(BigDecimal antes, BigDecimal monto, BigDecimal total) {
        BigDecimal despues = antes.add(monto);
        BigDecimal mitad = mitad(total);
        boolean primero = antes.signum() == 0;
        if (despues.compareTo(total) >= 0) {
            return primero ? TipoPago.PAGO_TOTAL : TipoPago.CANCELACION_SALDO;
        }
        if (antes.compareTo(mitad) < 0) {
            int c = despues.compareTo(mitad);
            if (c == 0) {
                return TipoPago.ANTICIPO_50;
            }
            if (c > 0) {
                return TipoPago.ANTICIPO_SUPERIOR_50;
            }
            return primero ? TipoPago.ANTICIPO_DISENO : TipoPago.AMORTIZACION;
        }
        return TipoPago.AMORTIZACION;
    }

    /** ¿El tipo elegido calza con el monto? Devuelve el motivo si no calza (null si esta bien). */
    static String motivoSiNoCalza(TipoPago tipo, BigDecimal antes, BigDecimal monto, BigDecimal total) {
        BigDecimal despues = antes.add(monto);
        BigDecimal mitad = mitad(total);
        boolean primero = antes.signum() == 0;
        boolean completa = despues.compareTo(total) >= 0;
        return switch (tipo) {
            case PAGO_TOTAL -> primero && completa ? null
                    : "«Pago total» es un único pago por el 100% del pedido (" + total + " Bs)";
            case CANCELACION_SALDO -> !primero && completa ? null
                    : "«Cancelación del saldo restante» termina de pagar el pedido: el monto debe ser lo que falta";
            case ANTICIPO_DISENO -> primero && despues.compareTo(mitad) < 0 ? null
                    : "«Anticipo de diseño» es el primer pago y no llega al 50% (" + mitad + " Bs)";
            case ANTICIPO_50 -> antes.compareTo(mitad) < 0 && despues.compareTo(mitad) == 0 ? null
                    : "«Anticipo del 50%» debe dejar pagado exactamente el 50% del pedido (" + mitad + " Bs en total)";
            case ANTICIPO_SUPERIOR_50 -> antes.compareTo(mitad) < 0 && despues.compareTo(mitad) > 0 && !completa ? null
                    : "«Anticipo superior al 50%» debe pasar del 50% (" + mitad + " Bs) sin completar el total";
            case AMORTIZACION -> !primero && !completa ? null
                    : primero ? "El primer pago no es una amortización: elige un anticipo o el pago total"
                              : "Este monto completa el pedido: elige «Cancelación del saldo restante»";
        };
    }

    private static BigDecimal mitad(BigDecimal total) {
        return total.divide(BigDecimal.valueOf(2), 2, RoundingMode.HALF_UP);
    }

    @Override
    public PagoResponse registrar(PagoRequest request, Archivos.Subido comprobante, Integer idUsuario) {
        Pedido pedido = pedidoRepository.findById(request.idPedido())
                .orElseThrow(() -> new RecursoNoEncontradoException("Pedido no encontrado: " + request.idPedido()));

        if (pedido.getEstadoPedido() == EstadoPedido.CANCELADO) {
            throw new ReglaDeNegocioException("El pedido " + pedido.getNroHoja() + " esta cancelado; no admite pagos");
        }

        boolean esQr = Pago.METODO_QR.equals(request.metodoPago());
        String nroComprobante = esQr ? limpiar(request.nroComprobanteQr()) : null;
        if (esQr) {
            if (nroComprobante == null) {
                throw new ReglaDeNegocioException("Para pagos por QR el numero de comprobante es obligatorio");
            }
            if (pagoRepository.existsByNroComprobanteQrAndEstadoConfirmacionNot(nroComprobante, EstadoConfirmacionPago.RECHAZADO)) {
                throw new DuplicadoException("El comprobante QR " + nroComprobante + " ya fue registrado");
            }
        }

        BigDecimal monto = request.montoPagado().setScale(2, RoundingMode.HALF_UP);
        TipoPago tipoPago;
        BigDecimal porcentaje;
        if (pedido.esProspecto()) {
            // V28: aun no hay total; todo deposito es anticipo de diseño y cuenta para el 50% al confirmar.
            if (request.tipoPago() != null && request.tipoPago() != TipoPago.ANTICIPO_DISENO) {
                throw new ReglaDeNegocioException("El prospecto " + pedido.getNroHoja() + " aún no es un pedido: "
                        + "sus pagos son «Anticipo de diseño»");
            }
            tipoPago = TipoPago.ANTICIPO_DISENO;
            porcentaje = null;
        } else {
            BigDecimal enVerificacion = pagoRepository.sumarPorPedidoYEstado(pedido.getIdPedido(), EstadoConfirmacionPago.PENDIENTE);
            BigDecimal disponible = pedido.getSaldoPendiente().subtract(enVerificacion);

            if (monto.compareTo(disponible) > 0) {
                String detalle = enVerificacion.signum() > 0
                        ? " (saldo " + pedido.getSaldoPendiente() + " Bs, de los cuales " + enVerificacion + " Bs ya estan en verificacion)"
                        : "";
                throw new ReglaDeNegocioException("El pago de " + monto + " Bs supera lo que falta pagar del pedido "
                        + pedido.getNroHoja() + ": " + disponible.max(BigDecimal.ZERO) + " Bs" + detalle);
            }

            // V18: tipo de pago. Si no viene, el que corresponde; si viene, debe calzar con el monto.
            BigDecimal antes = pedido.getMontoAnticipo().add(enVerificacion);
            BigDecimal total = pedido.getTotalPedido();
            tipoPago = request.tipoPago() != null ? request.tipoPago() : sugerir(antes, monto, total);
            String motivo = motivoSiNoCalza(tipoPago, antes, monto, total);
            if (motivo != null) {
                throw new ReglaDeNegocioException(motivo + ". Para " + monto + " Bs corresponde «"
                        + sugerir(antes, monto, total).getValorBd() + "».");
            }
            porcentaje = monto.multiply(BigDecimal.valueOf(100)).divide(total, 2, RoundingMode.HALF_UP);
        }
        Usuario registra = idUsuario == null ? null : entityManager.getReference(Usuario.class, idUsuario);

        Integer idArchivo = comprobante == null || comprobante.vacio() ? null
                : archivoService.guardarImagen(comprobante, "comprobantes", idUsuario);

        Pago pago = Pago.builder()
                .pedido(pedido)
                .montoPagado(monto)
                .moneda(pedido.getMoneda())
                .tipoPago(tipoPago)
                .porcentajeDelTotal(porcentaje)
                .detalle(limpiar(request.detalle()))
                .metodoPago(request.metodoPago())
                .archivoComprobante(idArchivo == null ? null : entityManager.getReference(Archivo.class, idArchivo))
                .nroComprobanteQr(nroComprobante)
                // Efectivo: se recibe en mano -> verificado. QR: espera revision.
                .estadoConfirmacion(esQr ? EstadoConfirmacionPago.PENDIENTE : EstadoConfirmacionPago.VERIFICADO)
                // V28: quien lo registro; el efectivo lo verifica quien lo recibio
                .usuarioRegistro(registra)
                .usuarioVerificacion(esQr ? null : registra)
                .fechaVerificacion(esQr ? null : OffsetDateTime.now(clock))
                .build();

        pagoRepository.saveAndFlush(pago);
        return toResponseConPedidoActualizado(pago);
    }

    @Override
    public PagoResponse verificar(Integer idPago, Integer idUsuario) {
        Pago pago = obtener(idPago);
        boolean admin = esAdministrador(idUsuario);
        if (!admin && pago.getUsuarioRegistro() != null && pago.getUsuarioRegistro().getIdUsuario().equals(idUsuario)) {
            throw new ReglaDeNegocioException("Tú registraste este pago: otra persona debe revisar el comprobante "
                    + "y verificarlo (control de pagos)");
        }
        if (pago.getEstadoConfirmacion() != EstadoConfirmacionPago.PENDIENTE) {
            throw new ReglaDeNegocioException("Solo se pueden verificar pagos pendientes (este esta '"
                    + pago.getEstadoConfirmacion().getValorBd() + "')");
        }
        if (pago.getPedido().getEstadoPedido() == EstadoPedido.CANCELADO) {
            throw new ReglaDeNegocioException("El pedido " + pago.getPedido().getNroHoja()
                    + " esta cancelado: rechaza este pago y gestiona la devolucion");
        }
        pago.setEstadoConfirmacion(EstadoConfirmacionPago.VERIFICADO);
        pago.setUsuarioVerificacion(entityManager.getReference(Usuario.class, idUsuario));
        pago.setFechaVerificacion(OffsetDateTime.now(clock));
        pagoRepository.saveAndFlush(pago);
        return toResponseConPedidoActualizado(pago);
    }

    @Override
    public PagoResponse rechazar(Integer idPago, Integer idUsuario, String motivo) {
        Pago pago = obtener(idPago);
        if (pago.getEstadoConfirmacion() == EstadoConfirmacionPago.RECHAZADO) {
            throw new ReglaDeNegocioException("El pago " + idPago + " ya estaba rechazado");
        }
        if (pago.getEstadoConfirmacion() == EstadoConfirmacionPago.VERIFICADO
                && YA_EN_PRODUCCION.contains(pago.getPedido().getEstadoPedido())) {
            throw new ReglaDeNegocioException("El pedido " + pago.getPedido().getNroHoja() + " ya está '"
                    + pago.getPedido().getEstadoPedido().getValorBd() + "': un pago verificado ya no se rechaza. "
                    + "Si hubo un error, regístralo con el Administrador como ajuste.");
        }
        pago.setEstadoConfirmacion(EstadoConfirmacionPago.RECHAZADO);
        pago.setUsuarioVerificacion(entityManager.getReference(Usuario.class, idUsuario));
        pago.setFechaVerificacion(OffsetDateTime.now(clock));
        pago.setMotivoRechazo(motivo.trim());
        pagoRepository.saveAndFlush(pago);
        return toResponseConPedidoActualizado(pago);
    }

    @Override
    @Transactional(readOnly = true)
    public PagoResponse buscarPorId(Integer idPago) {
        return toResponse(obtener(idPago));
    }

    @Override
    @Transactional(readOnly = true)
    public List<PagoResponse> listarPorPedido(Integer idPedido) {
        if (!pedidoRepository.existsById(idPedido)) {
            throw new RecursoNoEncontradoException("Pedido no encontrado: " + idPedido);
        }
        return pagoRepository.findByPedido_IdPedidoOrderByFechaPagoAsc(idPedido).stream()
                .map(this::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Page<PagoResponse> listarPendientesDeVerificacion(Pageable pageable) {
        return pagoRepository.findByEstadoConfirmacionOrderByFechaPagoAsc(EstadoConfirmacionPago.PENDIENTE, pageable)
                .map(this::toResponse);
    }

    // ------------------------------------------------------------------

    private Pago obtener(Integer idPago) {
        return pagoRepository.findById(idPago)
                .orElseThrow(() -> new RecursoNoEncontradoException("Pago no encontrado: " + idPago));
    }

    /**
     * El trigger trg_aplicar_pago acaba de cambiar monto_anticipo, saldo y
     * estado_pago del pedido directamente en la BD; el objeto Pedido en
     * memoria todavia tiene los valores viejos, asi que se relee.
     */
    private PagoResponse toResponseConPedidoActualizado(Pago pago) {
        entityManager.refresh(pago.getPedido());
        return toResponse(pago);
    }

    private PagoResponse toResponse(Pago p) {
        Pedido pedido = p.getPedido();
        return new PagoResponse(
                p.getIdPago(), pedido.getIdPedido(), pedido.getNroHoja(),
                p.getMontoPagado(), p.getMoneda(), p.getTipoPago(), p.getPorcentajeDelTotal(), p.getMetodoPago(),
                p.getComprobanteUrl(), p.getArchivoComprobante() == null ? null : p.getArchivoComprobante().getIdArchivo(),
                p.getNroComprobanteQr(), p.getDetalle(), p.getEstadoConfirmacion(), p.getFechaPago(),
                pedido.getSaldoPendiente(), pedido.getEstadoPago(),
                p.getUsuarioRegistro() == null ? null : p.getUsuarioRegistro().getNombre(),
                p.getUsuarioVerificacion() == null ? null : p.getUsuarioVerificacion().getNombre(),
                p.getFechaVerificacion(), p.getMotivoRechazo(), pedido.esProspecto());
    }

    private boolean esAdministrador(Integer idUsuario) {
        return idUsuario != null && usuarioRepository.findById(idUsuario)
                .map(u -> Roles.ADMINISTRADOR.equals(Roles.desdeNombreBd(u.getRol().getNombre())))
                .orElse(false);
    }

    private static String limpiar(String valor) {
        return StringUtils.hasText(valor) ? valor.trim() : null;
    }
}
