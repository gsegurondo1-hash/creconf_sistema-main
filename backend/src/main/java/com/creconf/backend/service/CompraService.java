package com.creconf.backend.service;

import com.creconf.backend.dto.CompraRequest;
import com.creconf.backend.dto.CompraResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface CompraService {

    /** Registra la compra y, en la misma transaccion, ingresa los insumos al inventario. */
    CompraResponse registrar(@Valid @NotNull CompraRequest request);

    CompraResponse buscarPorId(@NotNull Integer idCompra);

    /** Sin detalles (para grillas). */
    Page<CompraResponse> listar(Pageable pageable);

    Page<CompraResponse> listarPorProveedor(@NotNull Integer idProveedor, Pageable pageable);
}
