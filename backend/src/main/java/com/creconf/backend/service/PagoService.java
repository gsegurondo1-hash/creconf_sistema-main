package com.creconf.backend.service;

import jakarta.annotation.security.RolesAllowed;
import com.creconf.backend.seguridad.Roles;
import com.creconf.backend.dto.Archivos;
import com.creconf.backend.dto.PagoRequest;
import com.creconf.backend.dto.PagoResponse;
import com.creconf.backend.entity.TipoPago;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.util.List;

/**
 * Pagos de pedidos.
 *
 * Regla central: un pago solo cuenta para el pedido cuando esta
 * VERIFICADO. El efectivo entra verificado (se recibe en mano); el QR
 * entra PENDIENTE hasta que alguien revise el comprobante. La suma al
 * anticipo, el saldo y el estado de pago los calcula la BD (trigger
 * trg_aplicar_pago, V6), no este servicio.
 */
public interface PagoService {

    @RolesAllowed({Roles.ADMINISTRADOR, Roles.ASESOR})
    PagoResponse registrar(@Valid @NotNull PagoRequest request);

    /**
     * Igual, con la imagen del comprobante (opcional; PNG, JPG o WebP) y quien registra el pago
     * (de la sesion). Reglas del tipo de pago (V18), con lo ya pagado + lo que esta en verificacion:
     *   Anticipo de diseño          primer pago y no llega al 50%
     *   Anticipo del 50%            deja pagado exactamente el 50%
     *   Anticipo superior al 50%    pasa del 50% sin completar el total (sin haber llegado antes al 50%)
     *   Amortización del saldo      ya hubo pagos y no completa el total
     *   Cancelación del saldo       ya hubo pagos y completa el total
     *   Pago total                  primer pago y cubre el 100%
     * V28: en un PROSPECTO (aun sin total) todo pago es «Anticipo de diseño», sin tope.
     * Queda quien lo registro; el efectivo queda verificado por esa misma persona (lo recibio en mano).
     */
    @RolesAllowed({Roles.ADMINISTRADOR, Roles.ASESOR})
    PagoResponse registrar(@Valid @NotNull PagoRequest request, Archivos.Subido comprobante, Integer idUsuario);

    /** El tipo que corresponde a un monto en ese pedido (la pantalla lo propone al escribir el monto). */
    @RolesAllowed({Roles.ADMINISTRADOR, Roles.ASESOR})
    TipoPago tipoSugerido(@NotNull Integer idPedido, @NotNull BigDecimal monto);

    /** Imagen del comprobante del pago. Lanza RecursoNoEncontradoException si el pago no tiene imagen. */
    @RolesAllowed({Roles.ADMINISTRADOR, Roles.ASESOR})
    Archivos.Contenido comprobante(@NotNull Integer idPago);

    /**
     * PENDIENTE -> VERIFICADO. El monto se suma al pedido. V28: queda quien verifico y cuando, y quien
     * registro el pago no puede verificarlo el mismo (otra persona revisa el comprobante), salvo el
     * Administrador.
     */
    @RolesAllowed({Roles.ADMINISTRADOR, Roles.ASESOR})
    PagoResponse verificar(@NotNull Integer idPago, @NotNull Integer idUsuario);

    /**
     * PENDIENTE o VERIFICADO -> RECHAZADO, con el motivo. Si estaba verificado, se descuenta del pedido.
     * V28: un pago ya verificado no se rechaza cuando el pedido entro a produccion (la tela ya se corto).
     */
    @RolesAllowed({Roles.ADMINISTRADOR, Roles.ASESOR})
    PagoResponse rechazar(@NotNull Integer idPago, @NotNull Integer idUsuario,
                          @jakarta.validation.constraints.NotBlank(message = "Escribe por qué se rechaza el pago")
                          @jakarta.validation.constraints.Size(max = 500) String motivo);

    PagoResponse buscarPorId(@NotNull Integer idPago);

    @RolesAllowed({Roles.ADMINISTRADOR, Roles.ASESOR})
    List<PagoResponse> listarPorPedido(@NotNull Integer idPedido);

    /** Pagos QR esperando revision, del mas antiguo al mas nuevo. */
    @RolesAllowed({Roles.ADMINISTRADOR, Roles.ASESOR})
    Page<PagoResponse> listarPendientesDeVerificacion(Pageable pageable);
}
