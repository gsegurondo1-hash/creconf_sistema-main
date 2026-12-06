package com.creconf.backend.seguridad;

import com.creconf.backend.BuzonDePrueba;
import com.creconf.backend.IntegracionBase;
import com.creconf.backend.RelojDePrueba;
import com.creconf.backend.exception.ReglaDeNegocioException;
import com.creconf.backend.service.AccesoService;
import com.creconf.backend.service.RecuperacionService;
import com.creconf.backend.service.UsuarioService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** V15: recuperar la contraseña con un enlace de un solo uso enviado por correo. */
class RecuperacionIT extends IntegracionBase {

    private static final String NUEVA = "ClaveNueva2026";

    @Autowired RecuperacionService recuperacion;
    @Autowired AccesoService accesoService;
    @Autowired UsuarioService usuarioService;
    @Autowired CreconfUserDetailsService userDetailsService;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired BuzonDePrueba buzon;
    @Autowired RelojDePrueba reloj;
    @PersistenceContext EntityManager em;

    private DaoAuthenticationProvider login;

    @BeforeEach
    void preparar() {
        buzon.vaciar();
        login = new DaoAuthenticationProvider(passwordEncoder);
        login.setUserDetailsService(userDetailsService);
    }

    @AfterEach
    void limpiar() {
        reloj.restablecer();
        buzon.vaciar();
    }

    private boolean entra(String correo, String clave) {
        return login.authenticate(new UsernamePasswordAuthenticationToken(correo, clave)).isAuthenticated();
    }

    private int tokensDe(String correo) {
        em.flush();
        return jdbc.queryForObject("""
                SELECT COUNT(*) FROM token_restablecimiento t JOIN usuario u ON u.id_usuario = t.id_usuario
                WHERE u.email = ?""", Integer.class, correo);
    }

    private List<String> eventos(String correo) {
        em.flush();
        return jdbc.queryForList("""
                SELECT datos_nuevos ->> 'mensaje' FROM bitacora
                WHERE accion = 'SEGURIDAD' AND datos_nuevos ->> 'correo' = ? ORDER BY id_bitacora""",
                String.class, correo);
    }

    /** Pide el enlace para Ventas y devuelve el token que llego por correo. */
    private String pedirEnlace() {
        recuperacion.solicitar(VENTAS);
        return buzon.ultimo().token();
    }

    // ------------------------------------------------------------------ solicitar

    @Test
    void laRespuestaEsLaMismaExistaONoElCorreo() {
        // Ninguna de las dos lanza nada ni devuelve nada: la pantalla muestra siempre el mismo texto.
        assertThatCode(() -> recuperacion.solicitar(VENTAS)).doesNotThrowAnyException();
        assertThatCode(() -> recuperacion.solicitar("nadie@creconf.com")).doesNotThrowAnyException();
        assertThat(RecuperacionService.RESPUESTA_SOLICITUD)
                .isEqualTo("Si el correo está registrado, te enviamos un enlace");

        // Por dentro: solo al correo registrado le llega algo
        assertThat(buzon.mensajes()).hasSize(1);
        assertThat(buzon.ultimo().para()).isEqualTo(VENTAS);
        assertThat(buzon.ultimo().texto()).contains("http://localhost:8080/restablecer-contrasena?token=");
        assertThat(tokensDe(VENTAS)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM token_restablecimiento", Integer.class)).isEqualTo(1);
    }

    @Test
    void elCorreoNoDistingueMayusculas_yUnCorreoVacioSeRechaza() {
        recuperacion.solicitar("  Ventas@CRECONF.com ");
        assertThat(buzon.mensajes()).hasSize(1);
        assertThatThrownBy(() -> recuperacion.solicitar(" ")).isInstanceOf(ConstraintViolationException.class);
    }

    @Test
    void unaCuentaDeshabilitadaOUnClienteNoRecibenEnlace() {
        usuarioService.deshabilitar(idUsuarioPorEmail(ALMACEN));
        recuperacion.solicitar(ALMACEN);

        Integer idCliente = jdbc.queryForObject("SELECT id_rol FROM rol WHERE nombre = 'Cliente'", Integer.class);
        usuarioService.crear(idCliente, "portal.cliente", "Cliente Portal", null, "portal@cliente.com", "Portal1234", null);
        recuperacion.solicitar("portal@cliente.com");

        assertThat(buzon.mensajes()).isEmpty();
    }

    @Test
    void siElCorreoNoSePuedeEnviar_laRespuestaSigueSiendoLaMisma() {
        buzon.fallar(true);
        assertThatCode(() -> recuperacion.solicitar(VENTAS)).doesNotThrowAnyException();
    }

    @Test
    void maximoTresSolicitudesPorHora() {
        for (int i = 0; i < 5; i++) {
            recuperacion.solicitar(VENTAS);
        }
        assertThat(buzon.mensajes()).hasSize(3);
        assertThat(tokensDe(VENTAS)).isEqualTo(3);
        assertThat(eventos(VENTAS)).contains("Solicitud de recuperación de contraseña rechazada (máximo 3 por hora)");

        // El limite es por correo: otra cuenta si puede pedir
        recuperacion.solicitar(DISENO);
        assertThat(buzon.mensajes()).hasSize(4);

        // Pasada la hora se puede pedir de nuevo
        reloj.adelantar(Duration.ofMinutes(61));
        recuperacion.solicitar(VENTAS);
        assertThat(buzon.mensajes()).hasSize(5);
    }

    // ------------------------------------------------------------------ el token

    @Test
    void enLaBaseSoloSeGuardaElHash_yElTokenNoQuedaEnLaBitacora() {
        String token = pedirEnlace();
        em.flush();

        assertThat(token).hasSizeGreaterThanOrEqualTo(43); // 32 bytes en base64 sin relleno
        String guardado = jdbc.queryForObject("SELECT token_hash FROM token_restablecimiento", String.class);
        assertThat(guardado).hasSize(64).matches("[0-9a-f]{64}").isNotEqualTo(token);
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM bitacora
                WHERE COALESCE(datos_nuevos::TEXT, '') || COALESCE(datos_anteriores::TEXT, '') LIKE ?""",
                Integer.class, "%" + token + "%")).isZero();
    }

    @Test
    void dosSolicitudesDanTokensDistintos() {
        String uno = pedirEnlace();
        String dos = pedirEnlace();
        assertThat(uno).isNotEqualTo(dos);
    }

    @Test
    void elTokenVenceALos30Minutos() {
        String token = pedirEnlace();

        reloj.adelantar(Duration.ofMinutes(29));
        assertThat(recuperacion.enlaceVigente(token)).isTrue();

        reloj.adelantar(Duration.ofMinutes(2));
        assertThat(recuperacion.enlaceVigente(token)).isFalse();
        assertThatThrownBy(() -> recuperacion.restablecer(token, NUEVA))
                .isInstanceOf(ReglaDeNegocioException.class)
                .hasMessage("El enlace venció o ya fue usado. Pide uno nuevo.");
        assertThat(entra(VENTAS, "Ventas123")).isTrue(); // la contraseña no cambio
    }

    @Test
    void elTokenEsDeUnSoloUso() {
        String token = pedirEnlace();
        recuperacion.restablecer(token, NUEVA);

        assertThat(recuperacion.enlaceVigente(token)).isFalse();
        assertThatThrownBy(() -> recuperacion.restablecer(token, "OtraClave2027"))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("ya fue usado");
        assertThat(entra(VENTAS, NUEVA)).isTrue();
        assertThatThrownBy(() -> entra(VENTAS, "OtraClave2027")).isInstanceOf(BadCredentialsException.class);
        assertThatThrownBy(() -> entra(VENTAS, "Ventas123")).isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void alUsarUnEnlace_losDemasDelUsuarioSeInvalidan() {
        String primero = pedirEnlace();
        String segundo = pedirEnlace();

        recuperacion.restablecer(segundo, NUEVA);

        assertThat(recuperacion.enlaceVigente(primero)).isFalse();
        assertThatThrownBy(() -> recuperacion.restablecer(primero, "OtraClave2027"))
                .isInstanceOf(ReglaDeNegocioException.class);
    }

    @Test
    void unTokenInventadoOVacioNoSirve() {
        pedirEnlace();
        assertThat(recuperacion.enlaceVigente("no-existe")).isFalse();
        assertThat(recuperacion.enlaceVigente("")).isFalse();
        assertThat(recuperacion.enlaceVigente(null)).isFalse();
        assertThatThrownBy(() -> recuperacion.restablecer("no-existe", NUEVA))
                .isInstanceOf(ReglaDeNegocioException.class);
    }

    // ------------------------------------------------------------------ restablecer

    @Test
    void laContrasenaNuevaDebeCumplirLaPolitica() {
        String token = pedirEnlace();
        for (String mala : List.of("Abc1234", "abcdefg12", "sololetrasaqui", "1234567890", "password123", "")) {
            assertThatThrownBy(() -> recuperacion.restablecer(token, mala))
                    .as(mala).isInstanceOf(ReglaDeNegocioException.class)
                    .hasMessageContaining("entre 10 y 64 caracteres");
        }
        // Un intento con contraseña invalida no gasta el enlace
        assertThat(recuperacion.enlaceVigente(token)).isTrue();
        recuperacion.restablecer(token, "Abcdefgh12");
        assertThat(entra(VENTAS, "Abcdefgh12")).isTrue();
    }

    @Test
    void restablecerQuitaElBloqueoYPoneElContadorEnCero() {
        for (int i = 0; i < 5; i++) {
            accesoService.registrarLoginFallido(VENTAS);
        }
        assertThatThrownBy(() -> entra(VENTAS, "Ventas123")).isInstanceOf(LockedException.class);

        recuperacion.restablecer(pedirEnlace(), NUEVA);

        assertThat(entra(VENTAS, NUEVA)).isTrue();
        em.flush();
        assertThat(jdbc.queryForMap("SELECT intentos_fallidos, bloqueado_hasta FROM usuario WHERE email = ?", VENTAS))
                .containsEntry("intentos_fallidos", 0).containsEntry("bloqueado_hasta", null);
    }

    @Test
    void quedaRegistradoEnLaBitacora() {
        recuperacion.restablecer(pedirEnlace(), NUEVA);
        assertThat(eventos(VENTAS)).containsExactly(
                "Solicitud de recuperación de contraseña",
                "Contraseña restablecida con el enlace del correo");
    }

    // ------------------------------------------------------------------ cambiar estando conectado

    @Test
    void cambiarContrasena_pideLaActual_aplicaLaPolitica_eInvalidaLosEnlaces() {
        Integer idVentas = idUsuarioPorEmail(VENTAS);
        String token = pedirEnlace();

        assertThatThrownBy(() -> usuarioService.cambiarPassword(idVentas, "NoEsLaActual1", NUEVA))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("actual");
        assertThatThrownBy(() -> usuarioService.cambiarPassword(idVentas, "Ventas123", "sinnumeros"))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("una letra y un número");

        usuarioService.cambiarPassword(idVentas, "Ventas123", NUEVA);

        assertThat(entra(VENTAS, NUEVA)).isTrue();
        assertThat(recuperacion.enlaceVigente(token)).isFalse();
        assertThat(eventos(VENTAS)).contains("Contraseña cambiada por el propio usuario");
    }

    @Test
    void politicaDeContrasenas() {
        // V28: minimo 10, maximo 64 caracteres y 72 bytes, letra y numero, ni comunes ni con "creconf"
        assertThat(PoliticaContrasena.cumple("NuevaClave2026")).isTrue();
        assertThat(PoliticaContrasena.cumple("ñandúpampa26")).isTrue();
        assertThat(PoliticaContrasena.cumple("a1".repeat(32))).isTrue();      // 64 caracteres
        assertThat(PoliticaContrasena.cumple("Ventas123")).isFalse();         // 9 caracteres (las ya guardadas siguen entrando)
        assertThat(PoliticaContrasena.cumple("abcdefghij")).isFalse();        // sin numero
        assertThat(PoliticaContrasena.cumple("1234567890")).isFalse();        // sin letra
        assertThat(PoliticaContrasena.cumple("Password123")).isFalse();       // comun
        assertThat(PoliticaContrasena.cumple("MiCreconf2026")).isFalse();     // contiene creconf
        assertThat(PoliticaContrasena.cumple("a1".repeat(32) + "x")).isFalse(); // 65 caracteres
        assertThat(PoliticaContrasena.cumple("ñ".repeat(37) + "1")).isFalse(); // 38 caracteres pero 75 bytes
        assertThat(PoliticaContrasena.cumple(null)).isFalse();
    }
}
