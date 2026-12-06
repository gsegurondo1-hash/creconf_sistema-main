package com.creconf.backend.service;

import com.creconf.backend.dto.CotizacionRequest;
import com.creconf.backend.dto.CotizacionResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * Proformas: calculan el precio con las mismas reglas que un pedido (precio base + ajuste de la
 * talla, o el precio negociado). V20:
 *   tipo Personalizado: cualquier producto del portafolio (venta cruzada, incluso STRIVO).
 *   tipo STRIVO: solo prendas STRIVO que se venden por unidad.
 *   promociones: solo las vigentes el dia de la proforma.
 *   alianza: si el cliente tiene un club aliado vigente, su descuento se aplica solo sobre
 *   (subtotal + promociones) y queda quien lo aplico.
 */
public interface CotizacionService {

    CotizacionResponse cotizar(@Valid @NotNull CotizacionRequest request);

    /** Igual, guardando quien la hizo (para "alianza aplicada por"). */
    CotizacionResponse cotizar(@Valid @NotNull CotizacionRequest request, Integer idUsuario);

    CotizacionResponse buscarPorId(@NotNull Integer idCotizacion);

    List<CotizacionResponse> listarPorCliente(@NotNull Integer idCliente);

    /** Las ultimas proformas de todos los clientes (para la lista sin filtro). */
    List<CotizacionResponse> recientes(int maximo);

    /** La proforma en PDF (A4), para descargar o imprimir. */
    byte[] pdf(@NotNull Integer idCotizacion);
}
