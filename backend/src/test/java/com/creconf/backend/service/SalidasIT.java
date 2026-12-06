package com.creconf.backend.service;

import com.creconf.backend.IntegracionBase;
import com.creconf.backend.RelojDePrueba;
import com.creconf.backend.dto.Salidas;
import com.creconf.backend.entity.EstadoSalida;
import com.creconf.backend.entity.MoldeLista;
import com.creconf.backend.exception.ReglaDeNegocioException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Fase 3.7 (V25): salidas del taller (muestras, tallajes, otros) con estados por fecha y devolucion. */
class SalidasIT extends IntegracionBase {

    @Autowired SalidaTallerService salidas;
    @Autowired RelojDePrueba reloj;

    @AfterEach
    void relojNormal() {
        reloj.restablecer();
    }

    private LocalDate hoy() {
        return LocalDate.now(reloj);
    }

    private Salidas.Registrar tallaje(LocalDate compromiso, List<Salidas.Prenda> prendas) {
        return new Salidas.Registrar("Tallaje", idClientePorNombre("Carlos Medina"), idEmpleadoPorEmail(VENTAS),
                idEmpleadoPorEmail(PRODUCCION), null, "Para probar tallas del plantel", compromiso, prendas);
    }

    private static List<Salidas.Prenda> juego() {
        return List.of(new Salidas.Prenda(MoldeLista.HOMBRE, "M", "Conjunto", 2),
                new Salidas.Prenda(MoldeLista.NINO, "10", "Polera", 1),
                new Salidas.Prenda(MoldeLista.MUJER, "S", "Conjunto", 0)); // las filas en 0 se ignoran
    }

    @Test
    void registrar_numeraYGuardaPrendasPorMolde_yQuedaFuera() {
        var s = salidas.registrar(tallaje(hoy().plusDays(3), juego()), idUsuarioPorEmail(PRODUCCION));
        assertThat(s.nroSalida()).matches("SAL-\\d{4}-\\d{4}");
        assertThat(s.fechaSalida()).isNotNull();
        assertThat(s.estado()).isEqualTo(EstadoSalida.FUERA);
        assertThat(s.totalPrendas()).isEqualTo(3);
        assertThat(s.resumen()).contains("2 Conjunto Hombre M", "1 Polera Niño 10");
        assertThat(s.cliente()).isEqualTo("Carlos Medina");
        assertThat(s.asesor()).isEqualTo("Ventas");
        assertThat(s.encargado()).isEqualTo("Producción");
        assertThat(salidas.listar(null, "carlos")).extracting(Salidas.Salida::idSalida).contains(s.idSalida());

        var otra = salidas.registrar(tallaje(hoy().plusDays(1), juego()), idUsuarioPorEmail(PRODUCCION));
        int n = Integer.parseInt(s.nroSalida().substring(9));
        assertThat(otra.nroSalida()).endsWith(String.format("%04d", n + 1));
    }

    @Test
    void estados_venceHoy_vencido_yConteo() {
        Salidas.Conteo antes = salidas.conteo();
        var s = salidas.registrar(tallaje(hoy().plusDays(1), juego()), idUsuarioPorEmail(PRODUCCION));
        assertThat(salidas.conteo().fuera()).isEqualTo(antes.fuera() + 1);

        reloj.adelantar(Duration.ofDays(1));
        assertThat(salidas.buscar(s.idSalida()).estado()).isEqualTo(EstadoSalida.VENCE_HOY);
        assertThat(salidas.listar(EstadoSalida.VENCE_HOY, null)).extracting(Salidas.Salida::idSalida).contains(s.idSalida());

        reloj.adelantar(Duration.ofDays(3));
        var vencida = salidas.buscar(s.idSalida());
        assertThat(vencida.estado()).isEqualTo(EstadoSalida.VENCIDO);
        assertThat(vencida.diasDeAtraso()).isEqualTo(3);
        assertThat(salidas.conteo().vencidas()).isGreaterThanOrEqualTo(1);
    }

    @Test
    void devolver_registraFechaYQuienRecibe_yPasaAlHistorial() {
        var s = salidas.registrar(tallaje(hoy().plusDays(2), juego()), idUsuarioPorEmail(PRODUCCION));
        assertThatThrownBy(() -> salidas.devolver(new Salidas.Devolver(s.idSalida(), null, null, null)))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("quién recibe");
        var d = salidas.devolver(new Salidas.Devolver(s.idSalida(), idEmpleadoPorEmail(ALMACEN), "Delegado del club", "Completo"));
        assertThat(d.estado()).isEqualTo(EstadoSalida.DEVUELTO);
        assertThat(d.fechaDevolucion()).isNotNull();
        assertThat(d.recibe()).isEqualTo("Almacén");
        assertThat(d.devueltoPor()).isEqualTo("Delegado del club");
        assertThat(salidas.listar(null, null)).extracting(Salidas.Salida::idSalida).doesNotContain(s.idSalida());
        assertThat(salidas.listar(EstadoSalida.DEVUELTO, null)).extracting(Salidas.Salida::idSalida).contains(s.idSalida());
        assertThatThrownBy(() -> salidas.devolver(new Salidas.Devolver(s.idSalida(), idEmpleadoPorEmail(ALMACEN), null, null)))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("ya se devolvió");
    }

    @Test
    void validaciones() {
        Integer u = idUsuarioPorEmail(PRODUCCION);
        // fecha comprometida pasada
        assertThatThrownBy(() -> salidas.registrar(tallaje(hoy().minusDays(1), juego()), u))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("anterior a hoy");
        // tallaje sin cliente
        assertThatThrownBy(() -> salidas.registrar(new Salidas.Registrar("Tallaje", null, null, idEmpleadoPorEmail(PRODUCCION),
                null, null, hoy(), juego()), u))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("cliente");
        // sin prendas
        assertThatThrownBy(() -> salidas.registrar(tallaje(hoy(), List.of()), u))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("prendas");
        // talla que no es del molde
        assertThatThrownBy(() -> salidas.registrar(tallaje(hoy(), List.of(new Salidas.Prenda(MoldeLista.NINO, "XL", "Polera", 1))), u))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("Niño");
        // "Otro" puede ir solo con descripcion y sin cliente
        var otro = salidas.registrar(new Salidas.Registrar("Otro", null, null, idEmpleadoPorEmail(ALMACEN),
                "Rollo de tela de muestra para el proveedor", null, hoy().plusDays(5), List.of()), u);
        assertThat(otro.cliente()).isNull();
        assertThat(otro.prendas()).isEmpty();
    }
}
