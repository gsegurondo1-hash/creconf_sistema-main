package com.creconf.backend.service;

import com.creconf.backend.dto.AvanceProduccionResponse;
import com.creconf.backend.dto.EtapaResponse;
import com.creconf.backend.dto.IniciarEtapaRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * Linea de produccion: Corte -> Impresion -> Confeccion -> Plancha -> Terminado.
 * Cada etapa empieza solo con la anterior completa. Iniciar Corte pasa el
 * pedido a 'En Producción' (exige 50% pagado) y descuenta del inventario el
 * material de la ficha tecnica (si no alcanza, no empieza); completar Terminado lo pasa
 * a 'Listo para Despacho' (lo hace la BD, trigger de V8).
 */
public interface ProduccionService {

    EtapaResponse iniciarEtapa(@Valid @NotNull IniciarEtapaRequest request);

    /** Cierra la etapa; la BD calcula fecha de fin y horas reales. */
    EtapaResponse completarEtapa(@NotNull Integer idSeguimiento, String observaciones);

    AvanceProduccionResponse avance(@NotNull Integer idPedido);

    /** Tablero del taller: etapas abiertas ahora mismo, la mas antigua primero. */
    List<EtapaResponse> etapasEnCurso();
}
