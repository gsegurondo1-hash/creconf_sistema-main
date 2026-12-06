package com.creconf.backend.service;

import jakarta.validation.Valid;
import com.creconf.backend.dto.ProveedorRequest;
import com.creconf.backend.entity.Proveedor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface ProveedorService {
    Proveedor crear(@Valid ProveedorRequest request);
    Proveedor actualizar(Integer idProveedor, @Valid ProveedorRequest request);
    Proveedor buscarPorId(Integer idProveedor);
    Page<Proveedor> listar(Pageable pageable);
    void deshabilitar(Integer idProveedor);
}
