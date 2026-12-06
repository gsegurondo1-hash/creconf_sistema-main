package com.creconf.backend.seguridad;

import com.creconf.backend.IntegracionBase;
import com.creconf.backend.config.UsuarioEnLaBase;
import com.creconf.backend.service.GestionUsuariosService;
import com.creconf.backend.service.UsuarioService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * V29: (1) cada conexion lleva al usuario conectado y la bitacora guarda el AUTOR de cada cambio;
 * (2) el usuario limitado de la base (creconf_app) lee y escribe datos pero no toca la bitacora, sus
 * triggers ni el historial de migraciones; (3) los cambios de cuenta avisan para cerrar sesiones.
 */
@RecordApplicationEvents
class AutorYRolDeLaAppIT extends IntegracionBase {

    @Autowired
    DataSource dataSource;
    @Autowired
    UsuarioService usuarios;
    @Autowired
    GestionUsuariosService gestion;
    @Autowired
    ApplicationEvents eventos;

    @AfterEach
    void sinSesion() {
        SecurityContextHolder.clearContext();
    }

    private static void conectado(Integer idUsuario) {
        CuentaCreconf c = new CuentaCreconf(idUsuario, null, "prueba@creconf.com", "x", "Prueba", "Administrador",
                true, false, List.of(new SimpleGrantedAuthority(Roles.autoridad(Roles.ADMINISTRADOR))));
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(c, null, c.getAuthorities()));
    }

    private String usuarioDeLaConexion() throws SQLException {
        try (Connection c = dataSource.getConnection(); Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT current_setting('app.id_usuario', true)")) {
            rs.next();
            return rs.getString(1);
        }
    }

    // ------------------------------------------------------------------ 1. autor

    @Test
    void cadaConexionLlevaAlUsuarioConectado() throws SQLException {
        assertThat(dataSource).isInstanceOf(UsuarioEnLaBase.ConUsuario.class);
        Integer id = idUsuarioPorEmail(VENTAS);
        conectado(id);
        assertThat(usuarioDeLaConexion()).isEqualTo(String.valueOf(id));
        SecurityContextHolder.clearContext();
        assertThat(usuarioDeLaConexion()).isEmpty(); // la conexion reusada no se queda con el anterior
    }

    @Test
    void laBitacoraGuardaElAutorDelCambio() {
        Integer id = idUsuarioPorEmail(VENTAS);
        jdbc.queryForObject("SELECT set_config('app.id_usuario', ?, true)", String.class, String.valueOf(id));
        jdbc.update("UPDATE cliente SET telefono = '70000001' WHERE id_cliente = ?", idClientePorNombre("Carlos Medina"));
        Integer autor = jdbc.queryForObject("SELECT id_usuario FROM bitacora WHERE tabla_afectada = 'cliente' "
                + "ORDER BY id_bitacora DESC LIMIT 1", Integer.class);
        assertThat(autor).isEqualTo(id);
    }

    // ------------------------------------------------------------------ 2. usuario limitado de la base

    private void comoLaApp() {
        jdbc.execute("DO $$ BEGIN IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'creconf_app') "
                + "THEN CREATE ROLE creconf_app NOLOGIN; END IF; END $$");
        jdbc.execute("SELECT otorgar_permisos_app()");
        jdbc.execute("SET LOCAL ROLE creconf_app");
    }

    @Test
    void laAppLeeYEscribeDatos_yLaBitacoraSigueAgregando() {
        comoLaApp();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM cliente", Integer.class)).isPositive();
        int antes = jdbc.queryForObject("SELECT COUNT(*) FROM bitacora", Integer.class);
        assertThat(jdbc.update("UPDATE cliente SET telefono = '70000002' WHERE id_cliente = ?",
                idClientePorNombre("Carlos Medina"))).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM bitacora", Integer.class)).isEqualTo(antes + 1);
    }

    @Test
    void laAppNoPuedeModificarLaBitacora() {
        comoLaApp();
        assertThatThrownBy(() -> jdbc.update("UPDATE bitacora SET accion = 'ALERTA'"))
                .rootCause().hasMessageContaining("permission denied");
    }

    @Test
    void laAppNoPuedeApagarLosTriggersDeLaBitacora() {
        comoLaApp();
        assertThatThrownBy(() -> jdbc.execute("ALTER TABLE bitacora DISABLE TRIGGER trg_bitacora_inalterable"))
                .rootCause().hasMessageContaining("must be owner");
    }

    @Test
    void laAppNoVeElHistorialDeMigraciones() {
        comoLaApp();
        assertThatThrownBy(() -> jdbc.queryForObject("SELECT COUNT(*) FROM flyway_schema_history", Integer.class))
                .rootCause().hasMessageContaining("permission denied");
    }

    // ------------------------------------------------------------------ 3. cerrar sesiones

    @Test
    void losCambiosDeCuentaAvisanParaCerrarSesiones() {
        Integer ventas = idUsuarioPorEmail(VENTAS);
        usuarios.restablecerPassword(ventas, "NuevaClave2026");
        gestion.deshabilitar(idUsuarioPorEmail(DISENO), idUsuarioPorEmail(ADMIN));
        assertThat(eventos.stream(CuentaCambiada.class).map(CuentaCambiada::idUsuario))
                .contains(ventas, idUsuarioPorEmail(DISENO));
    }
}
