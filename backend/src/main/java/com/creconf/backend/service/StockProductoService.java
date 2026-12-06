package com.creconf.backend.service;

import com.creconf.backend.dto.StockProductoRequest;
import com.creconf.backend.dto.StockProductoResponse;
import com.creconf.backend.entity.TipoAlmacen;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/** Prendas terminadas en almacen (sobrantes, muestras, remate). */
public interface StockProductoService {

    StockProductoResponse registrar(@Valid @NotNull StockProductoRequest request);

    /** Saca unidades (venta de remate, entrega de muestra...). Si llega a 0, el registro se elimina. */
    StockProductoResponse retirar(@NotNull Integer idStockProducto, @NotNull @Min(1) Integer cantidad);

    /** tipo null = todos. */
    List<StockProductoResponse> listar(TipoAlmacen tipo);
}
