package com.creconf.backend.service;

import jakarta.annotation.security.RolesAllowed;
import com.creconf.backend.seguridad.Roles;
import com.creconf.backend.dto.EmitirFacturaRequest;
import com.creconf.backend.dto.FacturaResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;

/**
 * Facturacion. Se factura un pedido pagado en su totalidad, por su total.
 * Solo una factura EMITIDA por pedido; para corregirla se anula (con motivo)
 * y se emite otra. El CUF es simulado (sin integracion con el SIN).
 */
@RolesAllowed({Roles.ADMINISTRADOR, Roles.ASESOR})
public interface FacturaService {

    FacturaResponse emitir(@Valid @NotNull EmitirFacturaRequest request);

    FacturaResponse anular(@NotNull Integer idFactura, @NotBlank String motivo);

    /** Historial de facturas del pedido (emitida y anuladas), la mas nueva primero. */
    List<FacturaResponse> listarPorPedido(@NotNull Integer idPedido);

    Page<FacturaResponse> listar(Pageable pageable);
}
