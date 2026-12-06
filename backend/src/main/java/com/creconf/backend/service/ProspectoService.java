package com.creconf.backend.service;

import jakarta.annotation.security.RolesAllowed;
import com.creconf.backend.seguridad.Roles;
import com.creconf.backend.dto.Archivos;
import com.creconf.backend.dto.ClienteRequest;
import com.creconf.backend.dto.PedidoResponse;
import com.creconf.backend.dto.Prospectos;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

/**
 * V28 — Primer contacto con un cliente: el prospecto y su primer deposito (anticipo de diseño) en un
 * solo paso. Confirmar y descartar estan en PedidoService (son cambios del mismo registro).
 */
@RolesAllowed({Roles.ADMINISTRADOR, Roles.ASESOR})
public interface ProspectoService {

    /** Prospecto de un cliente ya registrado, con su deposito opcional (null = sin deposito todavia). */
    PedidoResponse nuevo(@Valid @NotNull Prospectos.Nuevo datos, @Valid Prospectos.Deposito deposito,
                         Archivos.Subido comprobante, Integer idUsuario);

    /** "Nuevo cliente" con su primer deposito: registra al cliente, el prospecto y el anticipo de diseño. */
    PedidoResponse nuevoCliente(@Valid @NotNull ClienteRequest cliente, @Valid @NotNull Prospectos.Nuevo datos,
                                @Valid @NotNull Prospectos.Deposito deposito, Archivos.Subido comprobante,
                                Integer idUsuario);
}
