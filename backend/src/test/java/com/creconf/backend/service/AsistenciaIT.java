package com.creconf.backend.service;

import com.creconf.backend.IntegracionBase;
import com.creconf.backend.RelojDePrueba;
import com.creconf.backend.dto.Asistencias;
import com.creconf.backend.exception.ReglaDeNegocioException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Duration;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Sexto ciclo (V31), CU32: control de asistencia de empleados. */
class AsistenciaIT extends IntegracionBase {

    @Autowired AsistenciaService asistencia;
    @Autowired RelojDePrueba reloj;

    @AfterEach
    void relojNormal() {
        reloj.restablecer();
    }

    private LocalDate hoy() {
        return LocalDate.now(reloj);
    }

    @Test
    void marcarEntrada_yLuegoSalida_calculaLasHoras() {
        Integer admin = idUsuarioPorEmail(ADMIN);
        var f = asistencia.marcarEntrada(idEmpleadoPorEmail(PRODUCCION), " llegó temprano ", admin);
        assertThat(f.fecha()).isEqualTo(hoy());
        assertThat(f.abierta()).isTrue();
        assertThat(f.minutos()).isNull();
        assertThat(f.observacion()).isEqualTo("llegó temprano");

        reloj.adelantar(Duration.ofHours(8).plusMinutes(30));
        var cerrada = asistencia.marcarSalida(f.idAsistencia(), admin);
        assertThat(cerrada.abierta()).isFalse();
        assertThat(cerrada.minutos()).isEqualTo(510L);
    }

    @Test
    void unaSolaEntradaPorDia_yUnaSolaSalida() {
        Integer admin = idUsuarioPorEmail(ADMIN);
        Integer emp = idEmpleadoPorEmail(VENTAS);
        var f = asistencia.marcarEntrada(emp, null, admin);
        assertThatThrownBy(() -> asistencia.marcarEntrada(emp, null, admin))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("ya tiene la entrada");
        reloj.adelantar(Duration.ofHours(1));
        asistencia.marcarSalida(f.idAsistencia(), admin);
        assertThatThrownBy(() -> asistencia.marcarSalida(f.idAsistencia(), admin))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("ya fue marcada");
    }

    @Test
    void empleadoDeshabilitado_noMarcaEntrada() {
        Integer emp = idEmpleadoPorEmail(DISENO);
        jdbc.update("UPDATE empleado SET habilitado = FALSE WHERE id_empleado = ?", emp);
        assertThatThrownBy(() -> asistencia.marcarEntrada(emp, null, idUsuarioPorEmail(ADMIN)))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("deshabilitado");
    }

    @Test
    void resumen_sumaHorasPorEmpleado_yCuentaLasEntradasSinSalida() {
        Integer admin = idUsuarioPorEmail(ADMIN);
        var a = asistencia.marcarEntrada(idEmpleadoPorEmail(PRODUCCION), null, admin);
        asistencia.marcarEntrada(idEmpleadoPorEmail(ALMACEN), null, admin);
        LocalDate dia = a.fecha(); // el reloj avanza horas: puede cruzar la medianoche
        reloj.adelantar(Duration.ofHours(4));
        asistencia.marcarSalida(a.idAsistencia(), admin);

        var resumen = asistencia.resumen(dia, dia);
        var prod = resumen.stream().filter(r -> r.idEmpleado().equals(a.idEmpleado())).findFirst().orElseThrow();
        assertThat(prod.dias()).isEqualTo(1);
        assertThat(prod.minutosTotales()).isEqualTo(240);
        assertThat(prod.sinSalida()).isZero();
        assertThat(resumen).filteredOn(r -> r.sinSalida() > 0).hasSize(1);
        assertThat(asistencia.listar(dia, dia, a.idEmpleado())).hasSize(1);
        assertThat(asistencia.listar(dia, dia, null)).extracting(Asistencias.Fila::idEmpleado).contains(a.idEmpleado());
    }

    @Test
    void periodoInvertido_seRechaza() {
        assertThatThrownBy(() -> asistencia.listar(hoy(), hoy().minusDays(1), null))
                .isInstanceOf(ReglaDeNegocioException.class);
    }

    @Test
    void cadaMarcaQuedaEnLaBitacora() {
        Integer admin = idUsuarioPorEmail(ADMIN);
        var f = asistencia.marcarEntrada(idEmpleadoPorEmail(VENTAS), null, admin);
        reloj.adelantar(Duration.ofHours(2));
        asistencia.marcarSalida(f.idAsistencia(), admin);
        Integer n = jdbc.queryForObject(
                "SELECT COUNT(*) FROM bitacora WHERE tabla_afectada = 'asistencia' AND registro_afectado = ?",
                Integer.class, f.idAsistencia());
        assertThat(n).isEqualTo(2);
    }
}
