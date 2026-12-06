package com.creconf.backend.service;

import jakarta.annotation.security.RolesAllowed;
import com.creconf.backend.seguridad.Roles;
import com.creconf.backend.dto.ClienteResponse;
import com.creconf.backend.dto.Comerciales;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * Promociones con vigencia y alianzas con clubes (V20). Los maneja el Administrador; el Asesor
 * usa las promociones vigentes al cotizar y la alianza del cliente se aplica sola en sus proformas.
 */
public interface ConveniosService {

    // promociones
    @RolesAllowed({Roles.ADMINISTRADOR})
    Comerciales.Promocion crearPromocion(@Valid @NotNull Comerciales.PromocionRequest r, Integer idUsuario);

    @RolesAllowed({Roles.ADMINISTRADOR})
    Comerciales.Promocion actualizarPromocion(@NotNull Integer idPromocion, @Valid @NotNull Comerciales.PromocionRequest r);

    @RolesAllowed({Roles.ADMINISTRADOR})
    void habilitarPromocion(@NotNull Integer idPromocion, boolean habilitada);

    /** Todas (vigentes, futuras y vencidas), las mas nuevas primero. */
    List<Comerciales.Promocion> promociones();

    /** Las que se pueden ofrecer hoy (habilitadas y dentro de su vigencia). */
    List<Comerciales.Promocion> promocionesVigentes();

    // alianzas
    @RolesAllowed({Roles.ADMINISTRADOR})
    Comerciales.Alianza crearAlianza(@Valid @NotNull Comerciales.AlianzaRequest r);

    @RolesAllowed({Roles.ADMINISTRADOR})
    Comerciales.Alianza actualizarAlianza(@NotNull Integer idAlianza, @Valid @NotNull Comerciales.AlianzaRequest r);

    @RolesAllowed({Roles.ADMINISTRADOR})
    void habilitarAlianza(@NotNull Integer idAlianza, boolean habilitada);

    List<Comerciales.Alianza> alianzas();

    /** Asigna (o quita, con idAlianza null) el club aliado de un cliente; queda quien y cuando. */
    @RolesAllowed({Roles.ADMINISTRADOR})
    ClienteResponse asignarAlianza(@NotNull Integer idCliente, Integer idAlianza, Integer idUsuario);
}
