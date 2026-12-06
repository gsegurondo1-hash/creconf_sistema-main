package com.creconf.backend.service;

import jakarta.validation.Valid;
import com.creconf.backend.dto.TipoProductoRequest;
import com.creconf.backend.entity.TipoProducto;
import java.util.List;

public interface TipoProductoService {
    TipoProducto crear(@Valid TipoProductoRequest request);
    TipoProducto actualizar(Integer idTipoProducto, @Valid TipoProductoRequest request);
    TipoProducto buscarPorId(Integer idTipoProducto);
    List<TipoProducto> listarHabilitados();
    void deshabilitar(Integer idTipoProducto);
}
