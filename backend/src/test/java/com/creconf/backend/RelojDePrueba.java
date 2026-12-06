package com.creconf.backend;

import com.creconf.backend.config.TiempoConfig;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;

/**
 * Reloj de las pruebas de integracion: marca la hora real de Bolivia, pero
 * una prueba puede adelantarlo (por ejemplo, para que venza un bloqueo de
 * 15 minutos sin esperar). Reemplaza al Clock de TiempoConfig por ser @Primary.
 * Quien lo adelante debe llamar restablecer() al terminar.
 */
@Component
@Primary
public class RelojDePrueba extends Clock {

    private volatile Duration adelanto = Duration.ZERO;

    public void adelantar(Duration cuanto) {
        adelanto = adelanto.plus(cuanto);
    }

    public void restablecer() {
        adelanto = Duration.ZERO;
    }

    @Override
    public ZoneId getZone() {
        return TiempoConfig.ZONA_BOLIVIA;
    }

    @Override
    public Clock withZone(ZoneId zona) {
        return Clock.offset(Clock.system(zona), adelanto);
    }

    @Override
    public Instant instant() {
        return Instant.now().plus(adelanto);
    }
}
