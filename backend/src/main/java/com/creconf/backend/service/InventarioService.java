package com.creconf.backend.service;

import com.creconf.backend.dto.KardexResponse;
import com.creconf.backend.dto.MovimientoRequest;
import com.creconf.backend.dto.MovimientoResponse;
import com.creconf.backend.dto.RequerimientoInsumoResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * Existencias de insumos. Las existencias SOLO cambian con movimientos
 * (la BD las actualiza por trigger y rechaza salidas sin stock).
 */
public interface InventarioService {

    /** Ajuste manual (merma, conteo fisico...). Exige motivo. */
    MovimientoResponse registrarMovimiento(@Valid @NotNull MovimientoRequest request);

    KardexResponse kardex(@NotNull Integer idInsumo);

    /** Insumos que necesita un pedido segun la ficha tecnica, frente al stock actual. */
    List<RequerimientoInsumoResponse> requerimientosDePedido(@NotNull Integer idPedido);

    /**
     * Lista de compras sugerida: lo que necesitan los pedidos que aun no se
     * cortan mas los insumos bajo su stock minimo.
     */
    List<RequerimientoInsumoResponse> necesidadesDeCompra();

    /**
     * Descuenta del inventario el material de un pedido al iniciar el Corte.
     * Si falta algo, no descuenta nada y dice que falta. Lo usa ProduccionService.
     */
    List<MovimientoResponse> consumirParaProduccion(@NotNull Integer idPedido, @NotNull Integer idUsuario);
}
