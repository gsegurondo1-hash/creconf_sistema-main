package com.creconf.backend.service;

import com.creconf.backend.dto.ReposicionRequest;
import com.creconf.backend.dto.ReposicionResponse;
import com.creconf.backend.entity.EstadoReposicion;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * Control de calidad: prendas con falla que hay que rehacer. Mientras un
 * pedido tenga reposiciones abiertas, no se puede completar la etapa
 * 'Terminado'.
 */
public interface ReposicionService {

    ReposicionResponse registrar(@Valid @NotNull ReposicionRequest request);

    ReposicionResponse cambiarEstado(@NotNull Integer idReposicion, @NotNull EstadoReposicion nuevoEstado);

    List<ReposicionResponse> listarPorPedido(@NotNull Integer idPedido);

    /** Reposiciones no cerradas (para el jefe de produccion). */
    List<ReposicionResponse> listarAbiertas();
}
