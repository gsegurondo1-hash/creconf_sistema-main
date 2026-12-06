package com.creconf.backend.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneId;

/**
 * Reloj de la aplicacion en hora de Bolivia. Los servicios piden la
 * fecha "de hoy" a este Clock en vez de llamar LocalDate.now() directo:
 * asi el servidor puede estar en UTC (Supabase, Render, etc.) y las
 * reglas de atraso siguen usando el dia correcto en Santa Cruz, y en
 * las pruebas se puede fijar una fecha.
 */
@Configuration
public class TiempoConfig {

    public static final ZoneId ZONA_BOLIVIA = ZoneId.of("America/La_Paz");

    @Bean
    public Clock clock() {
        return Clock.system(ZONA_BOLIVIA);
    }
}
