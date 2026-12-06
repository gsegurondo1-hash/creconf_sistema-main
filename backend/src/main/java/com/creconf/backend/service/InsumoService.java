package com.creconf.backend.service;

import jakarta.validation.Valid;
import com.creconf.backend.dto.InsumoRequest;
import com.creconf.backend.dto.InsumoResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import java.util.List;

public interface InsumoService {

    /** Alta de un insumo nuevo. existenciasActuales = stockInicial. */
    InsumoResponse crear(@Valid InsumoRequest request);

    /** Actualiza solo datos descriptivos (nombre, categoria, stockMinimo, etc).
     *  Nunca toca existenciasActuales: eso es exclusivo de MovimientoInventarioService (Ciclo 4). */
    InsumoResponse actualizarDatos(Integer idInsumo, @Valid InsumoRequest request);

    InsumoResponse buscarPorId(Integer idInsumo);

    Page<InsumoResponse> listar(Pageable pageable);

    /** Insumos con existencias_actuales <= stock_minimo, para el panel de alertas. */
    List<InsumoResponse> listarConAlerta();
}
