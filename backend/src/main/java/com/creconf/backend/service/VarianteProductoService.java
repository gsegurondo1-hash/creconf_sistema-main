package com.creconf.backend.service;

import jakarta.validation.Valid;
import com.creconf.backend.dto.VarianteProductoRequest;
import com.creconf.backend.entity.VarianteProducto;
import java.util.List;

public interface VarianteProductoService {
    VarianteProducto crear(@Valid VarianteProductoRequest request);
    List<VarianteProducto> listarPorProducto(Integer idProducto);
    void deshabilitar(Integer idVariante);
}
