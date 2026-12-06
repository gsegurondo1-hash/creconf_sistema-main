package com.creconf.backend.service;

import jakarta.validation.Valid;
import com.creconf.backend.dto.ClienteRequest;
import com.creconf.backend.dto.ClienteResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;

public interface ClienteService {

    /** Crea el Cliente, sin Usuario (los clientes no inician sesion).
     *  Lanza DuplicadoException si el nro_documento ya existe. */
    ClienteResponse registrar(@Valid ClienteRequest request);

    /** Igual que registrar, guardando quien lo registro (idUsuario de la sesion, para "Registrado por"). */
    ClienteResponse registrar(@Valid ClienteRequest request, Integer idUsuarioRegistra);

    ClienteResponse buscarPorId(Integer idCliente);

    Page<ClienteResponse> listar(Pageable pageable);

    /** Texto en nombre, documento o ciudad (vacio = todos). Ordenado por nombre. */
    Page<ClienteResponse> buscar(String texto, boolean incluirDeshabilitados, Pageable pageable);

    Page<ClienteResponse> buscarPorNombre(String nombre, Pageable pageable);

    Page<ClienteResponse> buscarPorCiudad(String ciudad, Pageable pageable);

    /** Nombre, telefono, ciudad y cumpleaños. El documento, "Cliente desde" y quien lo registro no cambian. */
    ClienteResponse actualizarDatos(Integer idCliente, @Valid ClienteRequest datos);

    /** Clientes habilitados que cumplen años hoy (los nacidos un 29 de febrero, el 28 en años no bisiestos). */
    List<ClienteResponse> cumpleanosDeHoy();

    /** Clientes habilitados que cumplen años en el mes (1-12), por dia y nombre. */
    List<ClienteResponse> cumpleanosDelMes(int mes);

    void deshabilitar(Integer idCliente);

    void habilitar(Integer idCliente);
}
