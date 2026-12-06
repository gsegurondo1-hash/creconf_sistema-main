package com.creconf.backend.service;

import com.creconf.backend.IntegracionBase;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * V27: ninguna tabla de public queda sin Row Level Security (si alguien enciende la Data API de
 * Supabase, no expone nada). Si esta prueba falla es porque una migracion nueva creo una tabla sin
 * "ALTER TABLE x ENABLE ROW LEVEL SECURITY".
 */
class SeguridadBaseIT extends IntegracionBase {

    @Test
    void todasLasTablasTienenRowLevelSecurity() {
        List<String> sinRls = jdbc.queryForList("""
                SELECT c.relname FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
                WHERE n.nspname = 'public' AND c.relkind = 'r' AND NOT c.relrowsecurity
                  AND c.relname <> 'flyway_schema_history'
                ORDER BY 1""", String.class);
        assertThat(sinRls).as("tablas sin Row Level Security").isEmpty();
    }

    @Test
    void laAppSigueLeyendoYEscribiendo_porqueEsLaDuenaDeLasTablas() {
        Integer clientes = jdbc.queryForObject("SELECT COUNT(*) FROM cliente", Integer.class);
        assertThat(clientes).isPositive();
        assertThat(pedidoNuevo(1).idPedido()).isNotNull();
    }
}
