package com.creconf.backend.service;

import com.creconf.backend.dto.FichaTecnicaRequest;
import com.creconf.backend.dto.FichaTecnicaResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/** Receta de produccion: cuanto de cada insumo lleva una prenda de cada producto. */
public interface FichaTecnicaService {

    /** Crea o actualiza la linea (producto, insumo). */
    FichaTecnicaResponse definir(@Valid @NotNull FichaTecnicaRequest request);

    void quitar(@NotNull Integer idFichaTecnica);

    List<FichaTecnicaResponse> listarPorProducto(@NotNull Integer idProducto);
}
