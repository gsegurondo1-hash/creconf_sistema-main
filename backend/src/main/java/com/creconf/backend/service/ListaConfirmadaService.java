package com.creconf.backend.service;

import com.creconf.backend.dto.Archivos;
import com.creconf.backend.dto.Listas;
import com.creconf.backend.entity.MoldeLista;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Lista confirmada de cada pedido (V22, Coordinador de listas). Se guarda solo el RESUMEN
 * (molde x talla x tipo de prenda); los nombres y numeros siguen en el Excel, que se puede
 * adjuntar como respaldo. El total debe cuadrar con las prendas del pedido. Corregir = nueva
 * version (las anteriores quedan). La primera confirmacion asigna el Nº de hoja de trabajo.
 */
public interface ListaConfirmadaService {

    List<Listas.TipoPrenda> tiposDePrenda();

    /** Agrega una columna nueva a la lista (p. ej. "Solo short"). No se repiten nombres. */
    Listas.TipoPrenda agregarTipoDePrenda(@NotBlank String nombre);

    /** Pedidos en "Coordinando Lista" que aun no tienen lista confirmada. */
    List<Listas.PedidoLista> porCargar();

    /** Pedidos con lista confirmada, los ultimos confirmados primero. */
    List<Listas.PedidoLista> confirmadas(int maximo);

    /**
     * Guarda la lista como version nueva. Primera vez: el pedido debe estar en "Coordinando Lista";
     * despues se puede corregir mientras el pedido no este entregado ni cancelado, diciendo que se
     * corrigio. respaldo (opcional) = el Excel de personalizacion; no se procesa.
     */
    Listas.Lista confirmar(@NotNull Listas.Confirmar datos, Archivos.Subido respaldo, @NotNull Integer idUsuario);

    Optional<Listas.Lista> vigente(@NotNull Integer idPedido);

    Listas.Lista version(@NotNull Integer idPedido, int version);

    List<Listas.Version> versiones(@NotNull Integer idPedido);

    /** El Excel de respaldo de una version. */
    Archivos.Contenido respaldo(@NotNull Integer idLista);

    /** Unidades por molde, talla y tipo de prenda de los pedidos con lista confirmada en el periodo. */
    Listas.Reporte unidades(@NotNull LocalDate desde, @NotNull LocalDate hasta, String linea, Integer idCliente);

    List<String> lineas();

    // ------------------------------------------------------------------ V23: tallas editables por molde

    /** Tallas de los tres moldes en su orden. incluirOcultas = tambien las que se ocultaron. */
    List<Listas.Talla> tallas(boolean incluirOcultas);

    /** Agrega una talla al final del molde (p. ej. "1" en Niño o "5XL" en Hombre). No se repite en el molde. */
    Listas.Talla agregarTalla(@NotNull MoldeLista molde, @NotBlank String nombre);

    /** Cambia el nombre. Las listas ya confirmadas conservan el nombre con el que se confirmaron. */
    Listas.Talla renombrarTalla(@NotNull Integer idTalla, @NotBlank String nombre);

    /** Sube (arriba = true) o baja la talla un lugar dentro de su molde. */
    void moverTalla(@NotNull Integer idTalla, boolean arriba);

    /** Oculta o vuelve a mostrar una talla (oculta = no aparece para listas nuevas). */
    void mostrarTalla(@NotNull Integer idTalla, boolean visible);

    /** Elimina una talla que nunca se uso; si ya se uso, hay que ocultarla. */
    void eliminarTalla(@NotNull Integer idTalla);

    /** Hoja de trabajo en PDF (A4) con la version indicada de la lista (null = la vigente). */
    byte[] hojaDeTrabajoPdf(@NotNull Integer idPedido, Integer version);
}
