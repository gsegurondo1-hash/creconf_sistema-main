package com.creconf.backend.service;

import com.creconf.backend.dto.Archivos;
import com.creconf.backend.dto.Strivo;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.util.List;

/**
 * Marca STRIVO (V19): stock de prendas por talla y color, y venta directa por unidad con pago unico.
 * El stock solo cambia por movimientos (trigger trg_aplicar_movimiento_strivo, la BD manda y no
 * deja vender mas de lo que hay). Solo se mueven prendas STRIVO que se venden "Por unidad".
 */
public interface StrivoService {

    /** Todas las tallas/colores STRIVO por unidad con su stock (texto en producto, coleccion, talla o color). */
    List<Strivo.Existencia> existencias(String texto, boolean soloBajoMinimo);

    /** Entrada de prendas (llegaron del taller o de un proveedor). Lo hace Almacen. */
    void ingresar(@NotNull Integer idVariante, int cantidad, String motivo, Integer idUsuario);

    /** Salida que no es venta (muestra, merma, regalo...), con motivo obligatorio. Lo hace Almacen. */
    void retirar(@NotNull Integer idVariante, int cantidad, String motivo, Integer idUsuario);

    void fijarMinimo(@NotNull Integer idVariante, int minimo);

    List<Strivo.Movimiento> movimientos(@NotNull Integer idVariante);

    /**
     * Venta directa: precio de cada prenda = precio base + ajuste de su talla. Descuenta el stock
     * (si falta, la BD rechaza toda la venta). Pago unico: efectivo o QR con nº de comprobante.
     */
    Strivo.Venta vender(@Valid @NotNull Strivo.VentaRequest venta, Archivos.Subido comprobante,
                        @NotNull Integer idEmpleadoVendedor, Integer idUsuario);

    /** Anula la venta (motivo obligatorio) y devuelve las prendas al stock. */
    Strivo.Venta anular(@NotNull Integer idVenta, String motivo, Integer idUsuario);

    Strivo.Venta buscar(@NotNull Integer idVenta);

    /** Ventas entre dos fechas (inclusive), de la mas nueva a la mas antigua. */
    List<Strivo.Venta> ventas(@NotNull LocalDate desde, @NotNull LocalDate hasta);

    Archivos.Contenido comprobante(@NotNull Integer idVenta);
}
