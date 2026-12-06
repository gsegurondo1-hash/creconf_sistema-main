package com.creconf.backend.service;

import jakarta.annotation.security.RolesAllowed;
import com.creconf.backend.seguridad.Roles;
import com.creconf.backend.dto.PedidoRequest;
import com.creconf.backend.dto.PedidoResponse;
import com.creconf.backend.dto.PedidoResumenResponse;
import com.creconf.backend.dto.Prospectos;
import com.creconf.backend.entity.EstadoPedido;
import jakarta.validation.Valid;
import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.NotNull;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.LocalDate;

public interface PedidoService {

    /**
     * Registra un pedido con sus lineas. Calcula total y prendas desde los
     * detalles; si una linea no trae precio usa el de catalogo. Si no se
     * manda nroHoja, genera PED-AAAA-NNNN.
     */
    @RolesAllowed({Roles.ADMINISTRADOR, Roles.ASESOR})
    PedidoResponse registrar(@Valid @NotNull PedidoRequest request);

    /**
     * V28: igual, con quien lo registra (de la sesion). Si alguna linea se cobra por debajo del catalogo
     * hace falta motivoPrecio (queda en la bitacora con su autor); precio 0 solo el Administrador.
     */
    @RolesAllowed({Roles.ADMINISTRADOR, Roles.ASESOR})
    PedidoResponse registrar(@Valid @NotNull PedidoRequest request, Integer idUsuario);

    // ------------------------------------------------------------------ V28: prospectos

    /** Prospecto: primer contacto, aun sin prendas ni total (numero PRO-AAAA-NNNN). */
    @RolesAllowed({Roles.ADMINISTRADOR, Roles.ASESOR})
    PedidoResponse registrarProspecto(@Valid @NotNull Prospectos.Nuevo datos, Integer idUsuario);

    /**
     * El cliente aprobo el diseño y confirmo: el prospecto se vuelve pedido (numero PED-…, entra a los
     * reportes) con sus prendas y fecha de entrega, y pasa a 'Coordinando Lista'. Exige diseño aprobado
     * y que el total cubra lo ya pagado.
     */
    @RolesAllowed({Roles.ADMINISTRADOR, Roles.ASESOR})
    PedidoResponse confirmarProspecto(@NotNull Integer idPedido, @Valid @NotNull Prospectos.Confirmar datos,
                                      Integer idUsuario);

    /** El cliente no siguio: el prospecto queda 'Cancelado' con el motivo en las observaciones. */
    @RolesAllowed({Roles.ADMINISTRADOR, Roles.ASESOR})
    PedidoResponse descartarProspecto(@NotNull Integer idPedido,
                                      @jakarta.validation.constraints.NotBlank(message = "Escribe el motivo") String motivo,
                                      Integer idUsuario);

    /** Prospectos, el mas reciente primero (sin los descartados, salvo que se pidan). */
    @RolesAllowed({Roles.ADMINISTRADOR, Roles.ASESOR})
    Page<PedidoResumenResponse> prospectos(boolean incluirDescartados, Pageable pageable);

    PedidoResponse buscarPorId(@NotNull Integer idPedido);

    PedidoResponse buscarPorNroHoja(@NotNull String nroHoja);

    Page<PedidoResumenResponse> listar(Pageable pageable);

    /** Solo pedidos confirmados (sin prospectos). Filtros opcionales: estado y cliente (null = todos) y solo los atrasados. Mas reciente primero. */
    Page<PedidoResumenResponse> buscar(EstadoPedido estado, Integer idCliente, boolean soloAtrasados, Pageable pageable);

    Page<PedidoResumenResponse> listarPorEstado(@NotNull EstadoPedido estado, Pageable pageable);

    Page<PedidoResumenResponse> listarPorCliente(@NotNull Integer idCliente, Pageable pageable);

    Page<PedidoResumenResponse> listarPorAsesor(@NotNull Integer idAsesor, Pageable pageable);

    /**
     * Cambio MANUAL de estado: solo cancelar (antes de producir) y pasar de
     * 'Diseño Aprobado' a 'Coordinando Lista'. El resto de estados los
     * mueven Diseño, Produccion y Despacho (ver EstadoPedido#comoSeLlega).
     */
    @RolesAllowed({Roles.ADMINISTRADOR, Roles.ASESOR})
    PedidoResponse cambiarEstado(@NotNull Integer idPedido, @NotNull EstadoPedido nuevoEstado);

    /** Reprograma la fecha de entrega (no aplica a pedidos entregados o cancelados). */
    @RolesAllowed({Roles.ADMINISTRADOR, Roles.ASESOR})
    PedidoResponse reprogramarEntrega(@NotNull Integer idPedido, @NotNull @FutureOrPresent LocalDate nuevaFecha);
}
