package com.creconf.backend.seguridad;

import com.creconf.backend.IntegracionBase;
import com.creconf.backend.exception.RecursoNoEncontradoException;
import com.creconf.backend.service.BitacoraService;
import com.creconf.backend.service.GestionUsuariosService;
import com.creconf.backend.service.ReporteService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.test.context.support.WithMockUser;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * V29: los permisos se revisan tambien en los SERVICIOS (@RolesAllowed), no solo en las pantallas.
 * Asi una API, una app movil o una integracion futura no pueden saltarse los roles. Aqui la seguridad
 * de metodos esta activa como en la aplicacion web (WebSecurityConfig: @EnableMethodSecurity).
 */
@Import(PermisosServiciosIT.ConSeguridadDeMetodos.class)
class PermisosServiciosIT extends IntegracionBase {

    @TestConfiguration
    @EnableMethodSecurity(jsr250Enabled = true)
    static class ConSeguridadDeMetodos {
    }

    @Autowired
    GestionUsuariosService gestion;
    @Autowired
    BitacoraService bitacora;
    @Autowired
    ReporteService reportes;

    @Test
    void sinSesion_unServicioProtegidoNoResponde() {
        SecurityContextHolder.clearContext();
        assertThatThrownBy(() -> pagoService.verificar(-1, 1))
                .isInstanceOf(AuthenticationCredentialsNotFoundException.class);
    }

    @Test
    @WithMockUser(roles = Roles.DISENADOR)
    void elDisenadorNoVerificaPagos_niVeLaBitacora_niGestionaUsuarios() {
        assertThatThrownBy(() -> pagoService.verificar(-1, 1)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> bitacora.tablas()).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> gestion.listar(null)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> reportes.ventasMensuales(2026)).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    @WithMockUser(roles = Roles.ASESOR)
    void elAsesorPasaElPermisoDePagos_peroNoAdministra() {
        // pasa el permiso y llega a la regla de negocio (el pago no existe)
        assertThatThrownBy(() -> pagoService.verificar(-1, 1)).isInstanceOf(RecursoNoEncontradoException.class);
        assertThatThrownBy(() -> gestion.listar(null)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> reportes.rankingAsesores()).isInstanceOf(AccessDeniedException.class);
        assertThat(reportes.dashboard()).isNotNull(); // el Inicio lo usan todos los roles
    }

    @Test
    @WithMockUser(roles = Roles.ADMINISTRADOR)
    void elAdministradorEntraATodo() {
        assertThat(gestion.listar(null)).isNotEmpty();
        assertThat(bitacora.tablas()).isNotNull();
        assertThat(reportes.ventasMensuales(2026)).hasSize(12);
    }

    @Test
    @WithMockUser(roles = Roles.DISENADOR)
    void loQueNoEsSensibleSigueAbiertoParaElPersonal() {
        Integer idPedido = jdbc.queryForObject("SELECT MIN(id_pedido) FROM pedido", Integer.class);
        assertThat(pedidoService.buscarPorId(idPedido).idPedido()).isEqualTo(idPedido);
    }
}
