package com.creconf.backend.seguridad;

import com.creconf.backend.IntegracionBase;
import com.creconf.backend.service.UsuarioService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;

/**
 * Login real contra la base de pruebas, con el mismo proveedor que usa
 * Spring Security en la app (DaoAuthenticationProvider + BCrypt).
 */
class LoginIT extends IntegracionBase {

    @Autowired CreconfUserDetailsService userDetailsService;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired UsuarioService usuarioService;

    private DaoAuthenticationProvider login;

    @BeforeEach
    void proveedor() {
        login = new DaoAuthenticationProvider(passwordEncoder);
        login.setUserDetailsService(userDetailsService);
    }

    private Authentication entrar(String usuario, String clave) {
        return login.authenticate(new UsernamePasswordAuthenticationToken(usuario, clave));
    }

    @Test
    void lasCincoCuentasEntranConSuCorreoYContrasena() {
        Map<String, String> rolEsperado = Map.of(
                "admin@creconf.com", Roles.ADMINISTRADOR, VENTAS, Roles.ASESOR, DISENO, Roles.DISENADOR,
                PRODUCCION, Roles.PRODUCCION, ALMACEN, Roles.ALMACEN);

        Map.of("admin@creconf.com", "Admin123", VENTAS, "Ventas123", DISENO, "Diseno123",
                PRODUCCION, "Produccion123", ALMACEN, "Almacen123").forEach((correo, clave) -> {
            Authentication a = entrar(correo, clave);
            CuentaCreconf cuenta = (CuentaCreconf) a.getPrincipal();
            assertThat(a.isAuthenticated()).as(correo).isTrue();
            assertThat(cuenta.getUsername()).isEqualTo(correo);
            assertThat(cuenta.getIdEmpleado()).as(correo + " es empleado").isNotNull();
            assertThat(cuenta.tieneRol(rolEsperado.get(correo))).as(correo).isTrue();
            assertThat(a.getAuthorities()).hasSize(1);
        });
    }

    @Test
    void elCorreoNoDistingueMayusculasNiEspacios() {
        assertThat(entrar("Admin@Creconf.com", "Admin123").isAuthenticated()).isTrue();
        assertThat(entrar("ADMIN@CRECONF.COM", "Admin123").isAuthenticated()).isTrue();
        assertThat(entrar("  ventas@creconf.com ", "Ventas123").isAuthenticated()).isTrue();
        assertThat(((CuentaCreconf) entrar("Diseno@creconf.com", "Diseno123").getPrincipal()).getNombre()).isEqualTo("Diseño");
    }

    @Test
    void laContrasenaSiDistingueMayusculas() {
        assertThatThrownBy(() -> entrar("admin@creconf.com", "admin123")).isInstanceOf(BadCredentialsException.class);
        assertThatThrownBy(() -> entrar("admin@creconf.com", "ADMIN123")).isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void elUsernameYaNoSirveParaEntrar_niUnCorreoQueNoExiste() {
        assertThatThrownBy(() -> entrar("admin", "Admin123")).isInstanceOf(BadCredentialsException.class);
        assertThatThrownBy(() -> entrar("nadie@creconf.com", "Admin123")).isInstanceOf(BadCredentialsException.class);
        assertThatThrownBy(() -> entrar("", "Admin123")).isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void elMensajeEsElMismoExistaONoElCorreo() {
        String conCorreoExistente = catchThrowable(() -> entrar("admin@creconf.com", "mala")).getMessage();
        String conCorreoInexistente = catchThrowable(() -> entrar("nadie@creconf.com", "mala")).getMessage();
        assertThat(conCorreoExistente).isEqualTo(conCorreoInexistente);
    }

    @Test
    void unClienteNoPuedeIniciarSesion_aunqueTengaUsuario() {
        Integer idCliente = jdbc.queryForObject("SELECT id_rol FROM rol WHERE nombre = 'Cliente'", Integer.class);
        usuarioService.crear(idCliente, "portal.cliente", "Cliente Portal", null, "Portal@Cliente.com", "Portal1234", null);
        assertThatThrownBy(() -> entrar("portal@cliente.com", "Portal1234")).isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void usuarioDeshabilitado_noEntra() {
        usuarioService.deshabilitar(idUsuarioPorEmail(VENTAS));
        assertThatThrownBy(() -> entrar(VENTAS, "Ventas123")).isInstanceOf(DisabledException.class);
    }

    @Test
    void empleadoDeshabilitado_noEntra() {
        empleadoService.deshabilitar(idEmpleadoPorEmail(ALMACEN));
        assertThatThrownBy(() -> entrar(ALMACEN, "Almacen123")).isInstanceOf(DisabledException.class);
    }

    @Test
    void unRolDeshabilitado_noBloqueaElLogin() {
        // La cuenta depende solo del usuario y su empleado, no de rol.habilitado.
        jdbc.update("UPDATE rol SET habilitado = FALSE WHERE nombre = 'Diseñador'");
        assertThat(entrar(DISENO, "Diseno123").isAuthenticated()).isTrue();
    }
}
