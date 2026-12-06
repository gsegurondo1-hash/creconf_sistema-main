package com.creconf.backend.seguridad;

/**
 * Evento: cambio que obliga a cerrar las sesiones abiertas de esa cuenta (rol cambiado, cuenta
 * deshabilitada o eliminada, contraseña nueva, verificacion en dos pasos quitada). Lo publica el
 * servicio dentro de su transaccion; la aplicacion web lo escucha DESPUES del commit y expira las
 * sesiones de esa persona (menos la de quien hizo el cambio, si es ella misma).
 */
public record CuentaCambiada(Integer idUsuario, String motivo) {
}
