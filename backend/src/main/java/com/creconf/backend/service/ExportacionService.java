package com.creconf.backend.service;

import com.creconf.backend.dto.Exportacion;
import jakarta.validation.constraints.NotNull;

/**
 * Descargas en PDF y en hoja de calculo (.xlsx, que se abre en Excel y en Google Sheets). Cada descarga
 * queda en la bitacora (quien, que y cuantas filas): sacar datos del sistema siempre deja rastro.
 * Los permisos son los de la pantalla que arma la tabla (la tabla solo trae lo que esa persona ya ve).
 */
public interface ExportacionService {

    /** Mas filas que esto no caben en un PDF legible: para eso esta la hoja de calculo. */
    int MAX_FILAS_PDF = 5_000;
    /** Tope de la hoja de calculo (memoria de la nube). */
    int MAX_FILAS_XLSX = 50_000;

    byte[] exportar(@NotNull Exportacion.Tabla tabla, @NotNull Exportacion.Formato formato, Integer idUsuario);

    /** "ventas-mensuales-2026_2026-11-22.xlsx": sin tildes ni espacios, con la fecha de hoy. */
    String nombreArchivo(@NotNull String titulo, @NotNull Exportacion.Formato formato);
}
