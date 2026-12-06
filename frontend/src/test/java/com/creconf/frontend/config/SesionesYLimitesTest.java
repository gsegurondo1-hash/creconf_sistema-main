package com.creconf.frontend.config;

import com.creconf.backend.seguridad.CuentaCreconf;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.session.SessionRegistryImpl;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** V29: cierre de sesiones al cambiar una cuenta y limite de intentos de login por IP. */
class SesionesYLimitesTest {

    private static CuentaCreconf cuenta(int id, String correo) {
        return new CuentaCreconf(id, null, correo, "x", "Prueba", "Asesor", true, false,
                List.of(new SimpleGrantedAuthority("ROLE_ASESOR")));
    }

    @Test
    void alCambiarUnaCuenta_seCierranSusSesiones_menosLaDeQuienHizoElCambio() {
        SessionRegistryImpl registro = new SessionRegistryImpl();
        registro.registerNewSession("celular", cuenta(7, "ventas@creconf.com"));
        registro.registerNewSession("pc", cuenta(7, "ventas@creconf.com"));
        registro.registerNewSession("otra", cuenta(8, "diseno@creconf.com"));

        int cerradas = new CierreDeSesiones(registro).cerrar(7, "pc");

        assertThat(cerradas).isEqualTo(1);
        assertThat(registro.getSessionInformation("celular").isExpired()).isTrue();
        assertThat(registro.getSessionInformation("pc").isExpired()).as("la de quien cambio su contraseña sigue").isFalse();
        assertThat(registro.getSessionInformation("otra").isExpired()).as("otras cuentas no se tocan").isFalse();
    }

    @Test
    void unaLlamadaDeVaadinDeUnaSesionCerradaLlevaAlLoginConElAviso() {
        assertThat(CierreDeSesiones.respuestaVaadin(""))
                .isEqualTo("for(;;);[{\"meta\":{\"redirect\":{\"url\":\"/login?error=sesion\"}}}]");
    }

    /** Reloj que se puede adelantar a mano. */
    private static final class Reloj extends Clock {
        Instant ahora = Instant.parse("2026-11-22T12:00:00Z");

        @Override
        public java.time.ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zona) {
            return this;
        }

        @Override
        public Instant instant() {
            return ahora;
        }
    }

    @Test
    void limitePorIp_bloqueaPasadoElTope_yLiberaAlPasarLaVentana() {
        Reloj reloj = new Reloj();
        LimiteDeIntentosPorIp limite = new LimiteDeIntentosPorIp(3, reloj);

        assertThat(limite.permitir("10.0.0.1")).isTrue();
        assertThat(limite.permitir("10.0.0.1")).isTrue();
        assertThat(limite.permitir("10.0.0.1")).isTrue();
        assertThat(limite.permitir("10.0.0.1")).as("el cuarto intento en 15 minutos").isFalse();
        assertThat(limite.permitir("10.0.0.2")).as("otra IP no se ve afectada").isTrue();

        reloj.ahora = reloj.ahora.plus(LimiteDeIntentosPorIp.VENTANA).plus(Duration.ofSeconds(1));
        assertThat(limite.permitir("10.0.0.1")).as("pasada la ventana vuelve a poder").isTrue();
    }
}
