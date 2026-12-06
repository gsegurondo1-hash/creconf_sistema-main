package com.creconf.backend.service;

import com.creconf.backend.dto.AsignarDisenoRequest;
import com.creconf.backend.dto.Archivos;
import com.creconf.backend.dto.DisenoResponse;
import com.creconf.backend.dto.Disenos;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.Optional;

/**
 * Ciclo del diseño de un pedido:
 *   asignar -> iniciarTrabajo -> subirMuestra -> aprobar
 *                     ^                              |
 *                     +---------- rechazar <---------+ (el cliente pide cambios)
 * Asignar pasa el pedido a 'Coordinando Diseño'; aprobar lo pasa a
 * 'Diseño Aprobado' (lo hace la BD, trigger de V8).
 */
public interface DisenoService {

    /** Crea el diseño del pedido con su diseñador, o cambia de diseñador si aun no se aprobo. */
    DisenoResponse asignar(@Valid @NotNull AsignarDisenoRequest request);

    /** El diseñador empieza (o retoma tras un rechazo) el trabajo. */
    DisenoResponse iniciarTrabajo(@NotNull Integer idDiseno);

    /** Registra el enlace del arte/muestra para mostrar al cliente. */
    DisenoResponse subirMuestra(@NotNull Integer idDiseno, @NotBlank String archivoMuestraUrl);

    /** El cliente aprueba la muestra. Exige que exista una muestra. */
    DisenoResponse aprobar(@NotNull Integer idDiseno);

    /** El cliente pide cambios; se guarda que pidio y se cuenta una revision. */
    DisenoResponse rechazar(@NotNull Integer idDiseno, @NotBlank String observacionesCliente);

    DisenoResponse buscarPorId(@NotNull Integer idDiseno);

    DisenoResponse buscarPorPedido(@NotNull Integer idPedido);

    /** Vacio si al pedido aun no se le asigno diseñador. */
    Optional<DisenoResponse> delPedido(@NotNull Integer idPedido);

    /** Diseños sin aprobar de un diseñador, el mas antiguo primero. */
    List<DisenoResponse> bandejaDelDisenador(@NotNull Integer idDisenador);

    /** Todos los diseños sin aprobar (para repartir carga entre diseñadores). */
    List<DisenoResponse> listarPendientes();

    // ------------------------------------------------------------------ V21: pautas, muestras y control mensual

    /** Referencias escritas por el asesor (vacio = sin texto). No se cambian con el diseño aprobado. */
    DisenoResponse guardarPautas(@NotNull Integer idDiseno, String texto);

    /** Agrega una imagen de referencia (PNG, JPG o WebP) a las pautas. */
    Disenos.PautaImagen agregarPautaImagen(@NotNull Integer idDiseno, @NotNull Archivos.Subido imagen, Integer idUsuario);

    void quitarPautaImagen(@NotNull Integer idPautaImagen);

    List<Disenos.PautaImagen> pautasImagen(@NotNull Integer idDiseno);

    /**
     * El diseñador carga la muestra como imagen: queda como nueva version (v1, v2...). Si el diseño
     * estaba Pendiente o Rechazado pasa a En Proceso (el diseñador ya esta trabajando). Avisa al
     * asesor del pedido en su campana para que coordine con el cliente.
     */
    DisenoResponse subirMuestraImagen(@NotNull Integer idDiseno, @NotNull Archivos.Subido imagen, String comentario,
                                      Integer idUsuario);

    /** Versiones de la muestra, la mas nueva primero. */
    List<Disenos.Muestra> muestras(@NotNull Integer idDiseno);

    /** Imagen de una pauta o de una muestra del diseño (solo si pertenece a ese diseño). */
    Archivos.Contenido imagen(@NotNull Integer idDiseno, @NotNull Integer idArchivo);

    /** Control mensual del año: por mes y diseñador, asignados, aprobados, revisiones y tiempo promedio. */
    List<Disenos.ResumenMensual> resumenMensual(int anio);
}
