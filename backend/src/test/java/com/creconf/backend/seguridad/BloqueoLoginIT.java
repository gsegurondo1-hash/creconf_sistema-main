package com.creconf.backend.seguridad;

import com.creconf.backend.IntegracionBase;
import com.creconf.backend.RelojDePrueba;
import com.creconf.backend.service.AccesoService;
import com.creconf.backend.service.UsuarioService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.AuthenticationEventPublisher;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * V14: limite de intentos con bloqueo temporal. Usa el mismo camino que la
 * app: el proveedor de Spring Security publica los eventos de fallo y de
 * exito, y EventosDeLogin lleva la cuenta.
 */
class BloqueoLoginIT extends IntegracionBase {

    private static final String CLAVE_VENTAS = "Ventas123";
    private static final String CLAVE_MALA = "ClaveEquivocada#99";

    @Autowired CreconfUserDetailsService userDetailsService;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired AuthenticationEventPublisher publicadorDeEventos;
    @Autowired SeguridadProperties propiedades;
    @Autowired AccesoService accesoService;
    @Autowired UsuarioService usuarioService;
    @Autowired RelojDePrueba reloj;
    @PersistenceContext EntityManager em;

    private ProviderManager login;

    @BeforeEach
    void proveedor() {
        DaoAuthenticationProvider proveedor = new DaoAuthenticationProvider(passwordEncoder);
        proveedor.setUserDetailsService(userDetailsService);
        login = new ProviderManager(proveedor);
        login.setAuthenticationEventPublisher(publicadorDeEventos);
    }

    @AfterEach
    void horaReal() {
        reloj.restablecer();
    }

    private Authentication entrar(String correo, String clave) {
        return login.authenticate(new UsernamePasswordAuthenticationToken(correo, clave));
    }

    private void fallar(String correo, int veces) {
        for (int i = 0; i < veces; i++) {
            assertThatThrownBy(() -> entrar(correo, CLAVE_MALA)).isInstanceOf(BadCredentialsException.class);
        }
    }

    private Map<String, Object> control(String correo) {
        em.flush(); // lo que cambio JPA debe estar en la BD antes de leer con SQL
        return jdbc.queryForMap(
                "SELECT intentos_fallidos, bloqueado_hasta, ultimo_acceso FROM usuario WHERE email = ?", correo);
    }

    private List<String> eventos(String correo) {
        em.flush();
        return jdbc.queryForList("""
                SELECT datos_nuevos ->> 'mensaje' FROM bitacora
                WHERE accion = 'SEGURIDAD' AND datos_nuevos ->> 'correo' = ? ORDER BY id_bitacora""",
                String.class, correo);
    }

    @Test
    void losValoresPorDefectoSonCincoIntentosYQuinceMinutos() {
        assertThat(propiedades.getMaxIntentos()).isEqualTo(5);
        assertThat(propiedades.getMinutosBloqueo()).isEqualTo(15);
    }

    @Test
    void cuatroFallosNoBloquean_elQuintoSi() {
        fallar(VENTAS, 4);
        assertThat(control(VENTAS).get("intentos_fallidos")).isEqualTo(4);
        assertThat(control(VENTAS).get("bloqueado_hasta")).isNull();

        fallar(VENTAS, 1);
        assertThat(control(VENTAS).get("intentos_fallidos")).isEqualTo(5);
        assertThat(control(VENTAS).get("bloqueado_hasta")).isNotNull();
        assertThat(accesoService.minutosDeBloqueoRestantes(VENTAS)).isEqualTo(15);
        assertThat(accesoService.minutosDeBloqueoRestantes("Ventas@Creconf.com")).isEqualTo(15);
    }

    @Test
    void bloqueada_noEntraNiConLaContrasenaCorrecta() {
        fallar(VENTAS, 5);
        assertThatThrownBy(() -> entrar(VENTAS, CLAVE_VENTAS)).isInstanceOf(LockedException.class);

        reloj.adelantar(Duration.ofMinutes(14));
        assertThatThrownBy(() -> entrar(VENTAS, CLAVE_VENTAS)).isInstanceOf(LockedException.class);
        assertThat(accesoService.minutosDeBloqueoRestantes(VENTAS)).isEqualTo(1);
        // Los intentos durante el bloqueo no lo alargan
        assertThat(control(VENTAS).get("intentos_fallidos")).isEqualTo(5);
    }

    @Test
    void alVencerElBloqueo_entra_yElContadorVuelveACero() {
        fallar(VENTAS, 5);
        reloj.adelantar(Duration.ofMinutes(15).plusSeconds(1));

        assertThat(accesoService.minutosDeBloqueoRestantes(VENTAS)).isZero();
        assertThat(entrar(VENTAS, CLAVE_VENTAS).isAuthenticated()).isTrue();

        assertThat(control(VENTAS).get("intentos_fallidos")).isEqualTo(0);
        assertThat(control(VENTAS).get("bloqueado_hasta")).isNull();
        assertThat(control(VENTAS).get("ultimo_acceso")).isNotNull();
    }

    @Test
    void alVencerElBloqueo_unFalloNuevoEmpiezaDeUno() {
        fallar(VENTAS, 5);
        reloj.adelantar(Duration.ofMinutes(16));

        fallar(VENTAS, 1);
        assertThat(control(VENTAS).get("intentos_fallidos")).isEqualTo(1);
        assertThat(control(VENTAS).get("bloqueado_hasta")).isNull();
        assertThat(entrar(VENTAS, CLAVE_VENTAS).isAuthenticated()).isTrue();
    }

    @Test
    void unLoginCorrectoPoneElContadorEnCero() {
        assertThat(control(VENTAS).get("ultimo_acceso")).isNull();
        fallar(VENTAS, 4);
        assertThat(entrar(VENTAS, CLAVE_VENTAS).isAuthenticated()).isTrue();
        assertThat(control(VENTAS).get("intentos_fallidos")).isEqualTo(0);
        assertThat(control(VENTAS).get("ultimo_acceso")).isNotNull();

        // Como volvio a 0, otros 4 fallos tampoco bloquean
        fallar(VENTAS, 4);
        assertThat(entrar(VENTAS, CLAVE_VENTAS).isAuthenticated()).isTrue();
    }

    @Test
    void elBloqueoEsPorCuenta_yUnCorreoInexistenteNoRompeNada() {
        fallar(VENTAS, 5);
        fallar("nadie@creconf.com", 7);

        assertThat(entrar(DISENO, "Diseno123").isAuthenticated()).isTrue();
        assertThat(accesoService.minutosDeBloqueoRestantes("nadie@creconf.com")).isZero();
        assertThat(eventos("nadie@creconf.com")).hasSize(7)
                .containsOnly("Inicio de sesión fallido (correo no registrado)");
    }

    @Test
    void unaCuentaDeshabilitadaNoSumaIntentos() {
        usuarioService.deshabilitar(idUsuarioPorEmail(ALMACEN));
        assertThatThrownBy(() -> entrar(ALMACEN, CLAVE_MALA)).isInstanceOf(DisabledException.class);
        assertThat(control(ALMACEN).get("intentos_fallidos")).isEqualTo(0);
    }

    @Test
    void laBitacoraRegistraFalloBloqueoDesbloqueoYLoginCorrecto_sinContrasenas() {
        fallar(VENTAS, 5);
        reloj.adelantar(Duration.ofMinutes(16));
        entrar(VENTAS, CLAVE_VENTAS);

        assertThat(eventos(VENTAS)).containsExactly(
                "Inicio de sesión fallido (intento 1 de 5)",
                "Inicio de sesión fallido (intento 2 de 5)",
                "Inicio de sesión fallido (intento 3 de 5)",
                "Inicio de sesión fallido (intento 4 de 5)",
                "Inicio de sesión fallido (intento 5 de 5)",
                "Cuenta bloqueada por 15 minutos tras 5 intentos fallidos",
                "Cuenta desbloqueada (venció el bloqueo)",
                "Inicio de sesión correcto");

        // Ni la contraseña mala ni la buena aparecen en ningun lado de la bitacora
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM bitacora
                WHERE COALESCE(datos_nuevos::TEXT, '') || COALESCE(datos_anteriores::TEXT, '') LIKE ?
                   OR COALESCE(datos_nuevos::TEXT, '') || COALESCE(datos_anteriores::TEXT, '') LIKE ?""",
                Integer.class, "%" + CLAVE_MALA + "%", "%" + CLAVE_VENTAS + "%")).isZero();
    }

    @Test
    void elControlDeAccesoNoLlenaLaBitacoraDeCambiosDeUsuario() {
        Integer idVentas = idUsuarioPorEmail(VENTAS);
        String cambios = "SELECT COUNT(*) FROM bitacora WHERE tabla_afectada = 'usuario' AND accion = 'UPDATE' AND registro_afectado = ?";
        Integer antes = jdbc.queryForObject(cambios, Integer.class, idVentas);

        fallar(VENTAS, 5);
        reloj.adelantar(Duration.ofMinutes(16));
        entrar(VENTAS, CLAVE_VENTAS);
        em.flush();
        assertThat(jdbc.queryForObject(cambios, Integer.class, idVentas)).isEqualTo(antes);

        // Un cambio de verdad (la contraseña) si se sigue registrando, y sin las columnas de control
        usuarioService.cambiarPassword(idVentas, CLAVE_VENTAS, "OtraClave#2026");
        em.flush();
        assertThat(jdbc.queryForObject(cambios, Integer.class, idVentas)).isEqualTo(antes + 1);
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM bitacora
                WHERE tabla_afectada = 'usuario' AND accion <> 'SEGURIDAD'
                  AND (jsonb_exists(datos_nuevos, 'intentos_fallidos') OR jsonb_exists(datos_nuevos, 'password'))""",
                Integer.class)).isZero();
    }
}
