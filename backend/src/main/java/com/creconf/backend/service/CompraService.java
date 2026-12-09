package com.creconf.backend.service;

import com.creconf.backend.dto.CompraRequest;
import com.creconf.backend.dto.CompraResponse;
import com.creconf.backend.dto.HistorialCompras;
import com.creconf.backend.seguridad.Roles;
import jakarta.annotation.security.RolesAllowed;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.LocalDate;

public interface CompraService {

    /** Registra la compra y, en la misma transaccion, ingresa los insumos al inventario. */
    CompraResponse registrar(@Valid @NotNull CompraRequest request);

    CompraResponse buscarPorId(@NotNull Integer idCompra);

    /** Sin detalles (para grillas). */
    Page<CompraResponse> listar(Pageable pageable);

    Page<CompraResponse> listarPorProveedor(@NotNull Integer idProveedor, Pageable pageable);

    /**
     * CU30 (sexto ciclo): historial de compras de un proveedor entre dos fechas (inclusive), con sus insumos y
     * el total comprado en bolivianos. Solo consulta: no cambia nada. Almacen y Administrador.
     */
    @RolesAllowed({Roles.ADMINISTRADOR, Roles.ALMACEN})
    HistorialCompras historialPorProveedor(@NotNull Integer idProveedor, @NotNull LocalDate desde,
                                           @NotNull LocalDate hasta);
}
