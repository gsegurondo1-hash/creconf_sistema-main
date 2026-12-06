package com.creconf.backend.service;

import com.creconf.backend.dto.Salidas;
import com.creconf.backend.entity.EstadoSalida;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * Salidas del taller (Fase 3.7, V25; reemplaza la planilla COD. 140503): muestras, tallajes prestados
 * a clientes y otros que salen y deben volver. La fecha y hora de salida y de devolucion las pone el
 * sistema. Estado segun la fecha comprometida: Fuera, Vence hoy, Vencido o Devuelto.
 */
public interface SalidaTallerService {

    /** Tipos de salida: Muestra, Tallaje, Otro. */
    List<String> tipos();

    /**
     * Registra una salida. Muestra y Tallaje van a un cliente y llevan al menos una prenda (molde, talla,
     * prenda, cantidad); "Otro" puede ir solo con descripcion. La fecha comprometida no puede ser pasada.
     */
    Salidas.Salida registrar(@NotNull Salidas.Registrar datos, @NotNull Integer idUsuario);

    /** Registra que volvio todo lo que salio, con quien lo recibe en el taller. */
    Salidas.Salida devolver(@NotNull Salidas.Devolver datos);

    /** estado null = las que siguen fuera (fuera, vence hoy y vencidas); DEVUELTO = historial de devueltas. */
    List<Salidas.Salida> listar(EstadoSalida estado, String texto);

    Salidas.Salida buscar(@NotNull Integer idSalida);

    Salidas.Conteo conteo();
}
