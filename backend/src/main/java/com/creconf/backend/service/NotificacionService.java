package com.creconf.backend.service;

import com.creconf.backend.dto.Notificaciones;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * Avisos para una persona (V21). Los crea el sistema (por ejemplo, al cargar una muestra de diseño
 * se avisa al asesor del pedido) y se leen en la campana de la barra superior.
 */
public interface NotificacionService {

    String MUESTRA_DISENO = "MUESTRA_DISENO";
    /** V22: el coordinador confirmo o corrigio la lista (aviso al asesor). */
    String LISTA_CONFIRMADA = "LISTA_CONFIRMADA";
    /** V22: un pedido paso a "Coordinando Lista" (aviso a los coordinadores). */
    String LISTA_POR_CARGAR = "LISTA_POR_CARGAR";
    /** V24: el taller bajo el pedido completo a Atencion al Cliente (aviso al asesor). */
    String PEDIDO_EN_ATC = "PEDIDO_EN_ATC";

    void notificar(@NotNull Integer idUsuario, @NotNull String tipo, @NotNull String titulo, String mensaje, String ruta);

    /** Las ultimas de la persona: primero las no leidas. */
    List<Notificaciones> recientes(@NotNull Integer idUsuario, int maximo);

    long sinLeer(@NotNull Integer idUsuario);

    /** Marca una como leida; solo la puede marcar su destinatario. */
    void marcarLeida(@NotNull Integer idNotificacion, @NotNull Integer idUsuario);

    void marcarTodasLeidas(@NotNull Integer idUsuario);
}
