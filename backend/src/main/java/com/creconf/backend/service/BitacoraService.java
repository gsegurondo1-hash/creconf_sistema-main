package com.creconf.backend.service;

import jakarta.annotation.security.RolesAllowed;
import com.creconf.backend.seguridad.Roles;
import com.creconf.backend.entity.Bitacora;
import com.creconf.backend.dto.BitacoraResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Para pedido/cliente/insumo/usuario, la bitacora se llena SOLA via
 * trigger de BD (ver V2__funciones_y_triggers.sql). Este service es
 * para el resto de tablas del Ciclo 1 (tipo_producto, producto,
 * variante_producto, proveedor) que no tienen trigger, y para dejar
 * trazabilidad de acciones que no son solo INSERT/UPDATE/DELETE.
 */
public interface BitacoraService {

    void registrar(Integer idUsuario, String tablaAfectada, Integer registroAfectado,
                    String accion, Map<String, Object> datosAnteriores, Map<String, Object> datosNuevos);

    /** Accion de los eventos de acceso y de administracion de usuarios (V14). */
    String ACCION_SEGURIDAD = "SEGURIDAD";

    /**
     * Evento de seguridad sobre un usuario (login, bloqueo, cambio de rol...).
     * idUsuarioActor es quien lo hizo e idUsuarioAfectado sobre quien; ambos
     * pueden ser null (por ejemplo, un login con un correo que no existe).
     * El actor va null cuando nadie se identifico (login fallido, pedir el
     * enlace de recuperacion): asi esos eventos no cuentan como "historial"
     * del usuario afectado a la hora de eliminarlo.
     * El detalle NUNCA debe llevar contraseñas ni tokens.
     */
    void registrarSeguridad(Integer idUsuarioActor, Integer idUsuarioAfectado, String mensaje,
                            Map<String, Object> detalle);

    @RolesAllowed({Roles.ADMINISTRADOR})
    Page<Bitacora> consultarPorRegistro(String tablaAfectada, Integer registroAfectado, Pageable pageable);

    @RolesAllowed({Roles.ADMINISTRADOR})
    Page<Bitacora> consultarTodo(Pageable pageable);

    /**
     * Auditoria con filtros opcionales (null = todos): tabla, accion, usuario y
     * rango de fechas en hora de Bolivia (ambos dias incluidos). Mas reciente primero.
     */
    @RolesAllowed({Roles.ADMINISTRADOR})
    Page<BitacoraResponse> buscar(String tabla, String accion, Integer idUsuario,
                                  LocalDate desde, LocalDate hasta, Pageable pageable);

    /** Tablas que tienen al menos un evento (para el filtro). */
    @RolesAllowed({Roles.ADMINISTRADOR})
    List<String> tablas();
}
