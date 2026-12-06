package com.creconf.backend.service;

import com.creconf.backend.dto.Taller;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Produccion por areas (Fase 3.6, V24). Control de calidad (rol Produccion) registra la ENTRADA y la
 * SALIDA del pedido en cada area del flujo; fecha y hora las pone el sistema. Al entrar a la primera
 * area (con la lista confirmada y 50% pagado) el pedido pasa a "En Producción", se descuenta el material
 * de la ficha tecnica y se copia el flujo vigente. Al terminar todas sus areas se BAJA a Atencion al
 * Cliente verificando que este completo: si lo esta queda "Listo para Despacho".
 * El flujo (areas, orden y metas) lo edita el Administrador.
 */
public interface TallerService {

    // ------------------------------------------------------------------ flujo (Administrador)

    List<Taller.Area> areas(boolean incluirOcultas);

    Taller.Area agregarArea(@NotBlank String nombre, BigDecimal metaHoras);

    /** Cambia nombre y meta. Los pedidos que ya copiaron el flujo conservan el nombre con el que lo copiaron. */
    Taller.Area editarArea(@NotNull Integer idArea, @NotBlank String nombre, BigDecimal metaHoras);

    void moverArea(@NotNull Integer idArea, boolean arriba);

    /** Oculta o muestra el area para los pedidos que empiecen desde ahora. */
    void mostrarArea(@NotNull Integer idArea, boolean visible);

    /** Elimina un area que ningun pedido uso; si ya se uso, hay que ocultarla. */
    void eliminarArea(@NotNull Integer idArea);

    // ------------------------------------------------------------------ control de calidad

    /** Registra la entrada del pedido a su siguiente area (la primera inicia la produccion). */
    Taller.Paso entrar(@NotNull Integer idPedido, @NotNull Integer idUsuario);

    /** Registra la salida del pedido del area donde esta. */
    Taller.Paso salir(@NotNull Integer idPedido, String observacion, @NotNull Integer idUsuario);

    /** Salida del area actual y entrada a la siguiente en un solo paso (misma hora). */
    Taller.Paso pasarASiguiente(@NotNull Integer idPedido, String observacion, @NotNull Integer idUsuario);

    List<Taller.Paso> recorrido(@NotNull Integer idPedido);

    /** true si el pedido se trabaja con el flujo de areas (false = sigue con las 5 etapas fijas de antes). */
    boolean usaFlujoDeAreas(@NotNull Integer idPedido);

    /** De estos pedidos, los que van por el flujo anterior (lo contrario de usaFlujoDeAreas), en una sola consulta. */
    java.util.Set<Integer> conFlujoAnterior(@NotNull java.util.Collection<Integer> idsPedido);

    Taller.Tablero tablero();

    // ------------------------------------------------------------------ bajada a ATC

    /**
     * Baja el pedido a Atencion al Cliente. Si esta completo (y si se contaron las prendas, cuadran) lo
     * recibe alguien de Ventas y el pedido queda "Listo para Despacho"; si no, no se baja y queda la
     * observacion de lo que falta.
     */
    Taller.Bajada bajarAAtc(@Valid @NotNull Taller.Bajar datos, @NotNull Integer idUsuario);

    List<Taller.Bajada> bajadas(@NotNull Integer idPedido);

    /** Planilla "Control de pedidos listos – ATC": las ultimas bajadas (completas o no). */
    List<Taller.Bajada> bajadasRecientes(int maximo);

    // ------------------------------------------------------------------ metricas

    /** Por area: pasos cerrados en el periodo, horas promedio y cuantos superaron la meta. */
    List<Taller.Metrica> metricas(@NotNull LocalDate desde, @NotNull LocalDate hasta);
}
