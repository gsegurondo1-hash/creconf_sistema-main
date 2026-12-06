package com.creconf.backend.seguridad;

import com.creconf.backend.config.TiempoConfig;
import com.creconf.backend.entity.Empleado;
import com.creconf.backend.entity.Rol;
import com.creconf.backend.entity.Usuario;
import com.creconf.backend.repository.EmpleadoRepository;
import com.creconf.backend.repository.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CreconfUserDetailsServiceTest {

    @Mock UsuarioRepository usuarioRepository;
    @Mock EmpleadoRepository empleadoRepository;
    CreconfUserDetailsService userDetailsService;
    final Clock reloj = Clock.fixed(Instant.parse("2026-03-10T15:00:00Z"), TiempoConfig.ZONA_BOLIVIA);

    @BeforeEach
    void servicio() {
        userDetailsService = new CreconfUserDetailsService(usuarioRepository, empleadoRepository, reloj);
    }

    @Test
    void buscaPorUsernameEnMinusculas_yNormalizaElRol() {
        Usuario u = usuario(7, "produccion", "Producción", true, true);
        when(usuarioRepository.buscarPorCorreo("produccion")).thenReturn(Optional.of(u));
        when(empleadoRepository.findByUsuario_IdUsuario(7)).thenReturn(Optional.of(empleado(3, true)));

        CuentaCreconf cuenta = userDetailsService.loadUserByUsername("  Produccion ");

        assertThat(cuenta.getUsername()).isEqualTo("produccion@creconf.com");
        assertThat(cuenta.getIdUsuario()).isEqualTo(7);
        assertThat(cuenta.getIdEmpleado()).isEqualTo(3);
        assertThat(cuenta.getNombre()).isEqualTo("Nombre produccion");
        assertThat(cuenta.getAuthorities()).extracting("authority").containsExactly("ROLE_PRODUCCION");
        assertThat(cuenta.isEnabled()).isTrue();
    }

    @Test
    void usuarioInexistente_oVacio() {
        when(usuarioRepository.buscarPorCorreo("nadie")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> userDetailsService.loadUserByUsername("nadie"))
                .isInstanceOf(UsernameNotFoundException.class);
        assertThatThrownBy(() -> userDetailsService.loadUserByUsername("  "))
                .isInstanceOf(UsernameNotFoundException.class);
    }

    @Test
    void deshabilitada_siElUsuarioEstaDeshabilitado() {
        when(usuarioRepository.buscarPorCorreo("ventas")).thenReturn(Optional.of(usuario(2, "ventas", "Asesor", false, true)));
        when(empleadoRepository.findByUsuario_IdUsuario(2)).thenReturn(Optional.of(empleado(2, true)));
        assertThat(userDetailsService.loadUserByUsername("ventas").isEnabled()).isFalse();
    }

    @Test
    void deshabilitada_siSuEmpleadoEstaDeshabilitado() {
        when(usuarioRepository.buscarPorCorreo("ventas")).thenReturn(Optional.of(usuario(2, "ventas", "Asesor", true, true)));
        when(empleadoRepository.findByUsuario_IdUsuario(2)).thenReturn(Optional.of(empleado(2, false)));
        assertThat(userDetailsService.loadUserByUsername("ventas").isEnabled()).isFalse();
    }

    @Test
    void habilitada_sinEmpleado_yAunqueElRolEsteDeshabilitado() {
        when(usuarioRepository.buscarPorCorreo("admin")).thenReturn(Optional.of(usuario(9, "admin", "Administrador", true, false)));
        when(empleadoRepository.findByUsuario_IdUsuario(9)).thenReturn(Optional.empty());
        CuentaCreconf cuenta = userDetailsService.loadUserByUsername("admin");
        assertThat(cuenta.isEnabled()).isTrue();
        assertThat(cuenta.getIdEmpleado()).isNull();
        assertThat(cuenta.tieneRol(Roles.ADMINISTRADOR)).isTrue();
    }

    @Test
    void bloqueada_soloMientrasBloqueadoHastaEsteEnElFuturo() {
        Usuario u = usuario(2, "ventas", "Asesor", true, true);
        when(usuarioRepository.buscarPorCorreo("ventas")).thenReturn(Optional.of(u));
        when(empleadoRepository.findByUsuario_IdUsuario(2)).thenReturn(Optional.of(empleado(2, true)));
        OffsetDateTime ahora = OffsetDateTime.now(reloj);

        assertThat(userDetailsService.loadUserByUsername("ventas").isAccountNonLocked()).isTrue();

        u.setBloqueadoHasta(ahora.plusMinutes(1));
        assertThat(userDetailsService.loadUserByUsername("ventas").isAccountNonLocked()).isFalse();

        u.setBloqueadoHasta(ahora.minusSeconds(1));
        assertThat(userDetailsService.loadUserByUsername("ventas").isAccountNonLocked()).isTrue();
    }

    @Test
    void elRolCliente_noPuedeIniciarSesion() {
        when(usuarioRepository.buscarPorCorreo("portal")).thenReturn(Optional.of(usuario(9, "portal", "Cliente", true, true)));
        assertThatThrownBy(() -> userDetailsService.loadUserByUsername("portal"))
                .isInstanceOf(UsernameNotFoundException.class)
                .hasMessage("Correo o contraseña incorrectos");
    }

    @Test
    void cadaRolTieneSuAreaFija() {
        assertThat(AreaPorRol.deNombreRolBd("Administrador")).contains("Gerencia");
        assertThat(AreaPorRol.deNombreRolBd("Asesor")).contains("Ventas");
        assertThat(AreaPorRol.deNombreRolBd("Diseñador")).contains("Diseño");
        assertThat(AreaPorRol.deNombreRolBd("Producción")).contains("Producción");
        assertThat(AreaPorRol.deNombreRolBd("Almacén")).contains("Almacén");
        assertThat(AreaPorRol.deNombreRolBd("Cliente")).isEmpty();
        assertThat(AreaPorRol.puedeIniciarSesion("Cliente")).isFalse();
    }

    @Test
    void rolesSinTildes() {
        assertThat(Roles.desdeNombreBd("Diseñador")).isEqualTo(Roles.DISENADOR);
        assertThat(Roles.desdeNombreBd("Almacén")).isEqualTo(Roles.ALMACEN);
        assertThat(Roles.desdeNombreBd("Administrador")).isEqualTo(Roles.ADMINISTRADOR);
    }

    private static Usuario usuario(int id, String username, String rol, boolean habilitado, boolean rolHabilitado) {
        return Usuario.builder()
                .idUsuario(id).username(username).email(username + "@creconf.com").nombre("Nombre " + username).password("{bcrypt}hash")
                .habilitado(habilitado)
                .rol(Rol.builder().nombre(rol).habilitado(rolHabilitado).build())
                .build();
    }

    private static Empleado empleado(int id, boolean habilitado) {
        return Empleado.builder().idEmpleado(id).habilitado(habilitado).build();
    }
}
