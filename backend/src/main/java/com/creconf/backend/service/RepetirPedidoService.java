package com.creconf.backend.service;

import com.creconf.backend.dto.PedidoResponse;
import com.creconf.backend.dto.Repeticiones;
import com.creconf.backend.seguridad.Roles;
import jakarta.annotation.security.RolesAllowed;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

/**
 * CU31 Repetir pedido anterior (sexto ciclo). A partir de un pedido confirmado se arma uno nuevo con el mismo
 * cliente, linea, observaciones y prendas (cantidades). Los precios son los de catalogo de hoy y solo entran
 * las variantes que siguen habilitadas. Sin pagos, sin diseño y sin personalizacion por prenda: es un pedido nuevo.
 */
@RolesAllowed({Roles.ADMINISTRADOR, Roles.ASESOR})
public interface RepetirPedidoService {

    /** Vista previa de lo que se crearia (no guarda nada). Fecha de entrega propuesta: hoy + 20 dias. */
    Repeticiones.Propuesta preparar(@NotNull Integer idPedido);

    /**
     * Crea el pedido nuevo con la propuesta. fechaEntrega null = hoy + 20 dias. Falla si el pedido original
     * es un prospecto, si el cliente esta deshabilitado o si ninguna prenda sigue disponible.
     */
    PedidoResponse repetir(@NotNull Integer idPedido, LocalDate fechaEntrega, @NotNull Integer idAsesor,
                           @NotNull Integer idUsuario);
}
