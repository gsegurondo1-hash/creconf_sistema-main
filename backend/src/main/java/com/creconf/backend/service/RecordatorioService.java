package com.creconf.backend.service;

import com.creconf.backend.dto.Recordatorio;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * Recordatorios (Fase 3.9): lo pendiente de hoy, calculado en vivo y reunido en un solo lugar (la campana
 * de la barra superior y el panel del Inicio). Muestras de diseño por coordinar, listas por cargar,
 * tallajes que vencen, pedidos listos sin recoger, pagos QR por verificar, cumpleaños del día, pedidos
 * sin cambio de estado por mas de 3 dias, y el resto de alertas del taller, despacho e inventario.
 * Solo devuelve los que tienen cantidad &gt; 0, los urgentes primero. La pantalla muestra a cada persona
 * solo los que puede abrir.
 */
public interface RecordatorioService {

    /** Mas de estos dias en el mismo estado = pedido estancado. */
    int DIAS_SIN_CAMBIO = 3;

    /**
     * @param idUsuario    quien mira
     * @param soloLoSuyo   true para quien no es Administrador: las muestras por coordinar son solo las de los
     *                     pedidos de ese asesor y los diseños por trabajar solo los de ese diseñador
     */
    List<Recordatorio> pendientes(@NotNull Integer idUsuario, boolean soloLoSuyo);
}
