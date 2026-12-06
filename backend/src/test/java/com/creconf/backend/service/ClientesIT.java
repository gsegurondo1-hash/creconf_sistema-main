package com.creconf.backend.service;

import com.creconf.backend.IntegracionBase;
import com.creconf.backend.RelojDePrueba;
import com.creconf.backend.config.TiempoConfig;
import com.creconf.backend.dto.ClienteRequest;
import com.creconf.backend.dto.ClienteResponse;
import com.creconf.backend.exception.ReglaDeNegocioException;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZonedDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Fase 3.1 (V17): cumpleaños, "Cliente desde" y "Registrado por". */
class ClientesIT extends IntegracionBase {

    @Autowired ClienteService clienteService;
    @Autowired RelojDePrueba reloj;
    @Autowired EntityManager em;

    @AfterEach
    void restablecerReloj() {
        reloj.restablecer();
    }

    private LocalDate hoy() {
        return LocalDate.now(reloj);
    }

    private ClienteResponse nuevo(String nombre, String documento, LocalDate cumple) {
        return clienteService.registrar(new ClienteRequest(nombre, null, documento, "Santa Cruz de la Sierra", cumple),
                idUsuarioPorEmail(VENTAS));
    }

    @Test
    void registrar_guardaClienteDesde_yQuienLoRegistro() {
        OffsetDateTime antes = OffsetDateTime.now().minusMinutes(1);
        ClienteResponse c = nuevo("Club Los Pinos", "70001", hoy().minusYears(30));

        assertThat(c.fechaRegistro()).isNotNull().isAfter(antes);
        assertThat(c.registradoPor()).isEqualTo(
                jdbc.queryForObject("SELECT nombre FROM usuario WHERE email = ?", String.class, VENTAS));
        assertThat(c.fechaNacimiento()).isEqualTo(hoy().minusYears(30));
    }

    @Test
    void registrarSinUsuario_quedaSinRegistrador() {
        ClienteResponse c = clienteService.registrar(new ClienteRequest("Colegio Norte", null, "70002", "Montero", null));
        assertThat(c.registradoPor()).isNull();
        assertThat(c.fechaNacimiento()).isNull();
        assertThat(c.fechaRegistro()).isNotNull();
    }

    @Test
    void clienteDesde_yRegistradoPor_sonDeSoloLectura() {
        ClienteResponse c = nuevo("Club Oriente Sub-17", "70003", null);
        OffsetDateTime desde = c.fechaRegistro();

        clienteService.actualizarDatos(c.idCliente(),
                new ClienteRequest("Club Oriente Sub-17", "591-7", "70003", "Warnes", hoy().minusYears(20)));
        em.flush();
        // aunque alguien intente cambiarlos directo en la base, el trigger los conserva
        jdbc.update("UPDATE cliente SET fecha_registro = now() - interval '5 years', registrado_por = NULL WHERE id_cliente = ?",
                c.idCliente());
        em.clear();

        ClienteResponse despues = clienteService.buscarPorId(c.idCliente());
        assertThat(despues.fechaRegistro()).isEqualTo(desde);
        assertThat(despues.registradoPor()).isEqualTo(c.registradoPor());
        assertThat(despues.ciudad()).isEqualTo("Warnes");
        assertThat(despues.fechaNacimiento()).isEqualTo(hoy().minusYears(20));
    }

    @Test
    void cumpleanos_noPuedeSerFuturoNiAnteriorA1900() {
        // lo frena la validacion del DTO (@Past) o, si se llama sin validar, el servicio: mismo mensaje
        assertThatThrownBy(() -> nuevo("Futuro", "70004", hoy().plusDays(1)))
                .isInstanceOfAny(ReglaDeNegocioException.class, jakarta.validation.ConstraintViolationException.class)
                .hasMessageContaining("fecha pasada");
        assertThatThrownBy(() -> nuevo("Antiguo", "70005", LocalDate.of(1899, 12, 31)))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("1900");
    }

    @Test
    void cumpleanosDeHoy_soloLosDeHoy_yHabilitados() {
        LocalDate hoy = hoy();
        ClienteResponse cumple = nuevo("Cumple Hoy", "70006", hoy.minusYears(25));
        ClienteResponse manana = nuevo("Cumple Mañana", "70007", hoy.plusDays(1).minusYears(25));
        ClienteResponse deshabilitado = nuevo("Cumple Pero Inactivo", "70008", hoy.minusYears(40));
        clienteService.deshabilitar(deshabilitado.idCliente());

        assertThat(clienteService.cumpleanosDeHoy()).extracting(ClienteResponse::idCliente)
                .contains(cumple.idCliente())
                .doesNotContain(manana.idCliente(), deshabilitado.idCliente());
    }

    @Test
    void cumpleanosDelMes_ordenadosPorDia() {
        int mes = hoy().getMonthValue();
        LocalDate base = LocalDate.of(1990, mes, 1);
        ClienteResponse dia10 = nuevo("Diez", "70009", base.withDayOfMonth(10));
        ClienteResponse dia2 = nuevo("Dos", "70010", base.withDayOfMonth(2));

        var lista = clienteService.cumpleanosDelMes(mes).stream().map(ClienteResponse::idCliente).toList();
        assertThat(lista).containsSubsequence(dia2.idCliente(), dia10.idCliente());
        assertThatThrownBy(() -> clienteService.cumpleanosDelMes(13)).isInstanceOf(ReglaDeNegocioException.class);
    }

    @Test
    void nacidoUn29DeFebrero_loFestejaEl28EnAnioNoBisiesto() {
        ClienteResponse bisiesto = nuevo("Nacido Bisiesto", "70011", LocalDate.of(1996, 2, 29));
        // adelantar el reloj al proximo 28 de febrero de un año no bisiesto, a mediodia
        LocalDate destino = LocalDate.of(hoy().getYear() + 1, 2, 28);
        while (destino.isLeapYear()) {
            destino = destino.plusYears(1);
        }
        ZonedDateTime mediodia = destino.atTime(12, 0).atZone(TiempoConfig.ZONA_BOLIVIA);
        reloj.adelantar(Duration.between(ZonedDateTime.now(TiempoConfig.ZONA_BOLIVIA), mediodia));

        assertThat(clienteService.cumpleanosDeHoy()).extracting(ClienteResponse::idCliente).contains(bisiesto.idCliente());
    }

    @Test
    void clientesAnteriores_tienenClienteDesdeRecuperado() {
        assertThat(jdbc.queryForObject("SELECT count(*) FROM cliente WHERE fecha_registro IS NULL", Integer.class)).isZero();
    }
}
