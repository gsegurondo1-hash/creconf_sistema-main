package com.creconf.backend.dto;

import java.time.OffsetDateTime;

/** Aviso de la campana (V21). ruta = pantalla de la app a la que lleva (o null). */
public record Notificaciones(Integer idNotificacion, String tipo, String titulo, String mensaje, String ruta,
                             boolean leida, OffsetDateTime fecha) {
}
