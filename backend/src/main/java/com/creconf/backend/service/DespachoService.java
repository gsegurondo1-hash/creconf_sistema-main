package com.creconf.backend.service;

import com.creconf.backend.dto.DespachoResponse;
import com.creconf.backend.dto.Despachos;
import com.creconf.backend.dto.ProgramarDespachoRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Entregas. Programar exige pedido 'Listo para Despacho' sin reposiciones
 * abiertas; confirmar la entrega exige saldo 0 y deja el pedido 'Entregado'.
 * Fase 3.8: delivery propio (repartidor, hora de salida, tiempo en ruta), envios
 * nacionales con numero de guia, vistas de seguimiento y constancia de entrega.
 */
public interface DespachoService {

    /** De estos pedidos, los que ya tienen despacho programado (una sola consulta). */
    java.util.Set<Integer> conDespacho(@NotNull java.util.Collection<Integer> idsPedido);

    DespachoResponse programar(@Valid @NotNull ProgramarDespachoRequest request);

    /** Nueva fecha (desde Programado u Observado); vuelve a 'Programado'. */
    DespachoResponse reprogramar(@NotNull Integer idAgenda, @NotNull @FutureOrPresent OffsetDateTime nuevaFecha, String motivo);

    /**
     * Sale el pedido (En Transito) con la hora del sistema. Delivery local exige el repartidor;
     * envio nacional exige el numero de guia. Un retiro en oficina no sale.
     */
    DespachoResponse marcarEnTransito(@Valid @NotNull Despachos.Salir salida);

    /** Problema en la entrega (cliente ausente, direccion mal...). Luego se reprograma. */
    DespachoResponse marcarObservado(@NotNull Integer idAgenda, @NotBlank String motivo);

    /**
     * Confirma la entrega con la hora del sistema y numera la constancia (CE-AAAA-NNNN). Exige saldo 0
     * y quien recibio (salvo en envios nacionales, donde puede no saberse).
     */
    DespachoResponse confirmarEntrega(@Valid @NotNull Despachos.Entregar entrega, @NotNull Integer idUsuario);

    DespachoResponse buscarPorPedido(@NotNull Integer idPedido);

    /** Vacio si el pedido aun no tiene entrega programada. */
    Optional<DespachoResponse> delPedido(@NotNull Integer idPedido);

    /** Agenda de entregas entre dos fechas (inclusive), en hora de Bolivia. */
    List<DespachoResponse> agenda(@NotNull LocalDate desde, @NotNull LocalDate hasta);

    /** Despachos no entregados, el mas proximo primero. */
    List<DespachoResponse> pendientes();

    /** Vista filtrada (en espera, sin recoger, en ruta, envios, con retraso, entregados) con busqueda opcional. */
    List<DespachoResponse> seguimiento(@NotNull Despachos.Vista vista, String texto);

    Despachos.Conteo conteo();

    /** Repartidores ya usados, para sugerirlos. */
    List<String> repartidores();

    /** Constancia de entrega en PDF (solo de un despacho entregado). */
    byte[] constanciaPdf(@NotNull Integer idAgenda);
}
