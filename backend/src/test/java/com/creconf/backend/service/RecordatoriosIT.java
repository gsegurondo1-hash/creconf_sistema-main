package com.creconf.backend.service;

import com.creconf.backend.IntegracionBase;
import com.creconf.backend.RelojDePrueba;
import com.creconf.backend.config.TiempoConfig;
import com.creconf.backend.dto.*;
import com.creconf.backend.entity.EstadoPedido;
import com.creconf.backend.entity.MoldeLista;
import com.creconf.backend.entity.TipoEntrega;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** Fase 3.9: recordatorios reunidos (campana e Inicio), calculados en vivo con el Clock. */
class RecordatoriosIT extends IntegracionBase {

    @Autowired RecordatorioService recordatorios;
    @Autowired SalidaTallerService salidas;
    @Autowired DespachoService despachos;
    @Autowired RelojDePrueba reloj;

    @AfterEach
    void relojNormal() {
        reloj.restablecer();
    }

    private Optional<Recordatorio> buscar(List<Recordatorio> l, String clave) {
        return l.stream().filter(r -> r.clave().equals(clave)).findFirst();
    }

    private long cantidad(Integer idUsuario, boolean soloLoSuyo, String clave) {
        return buscar(recordatorios.pendientes(idUsuario, soloLoSuyo), clave).map(Recordatorio::cantidad).orElse(0L);
    }

    @Test
    void muestrasPorCoordinar_soloLasDelAsesor_yDisenosSoloDelDisenador() {
        Integer ventas = idUsuarioPorEmail(VENTAS);
        Integer diseno = idUsuarioPorEmail(DISENO);
        long antesMuestras = cantidad(ventas, true, Recordatorio.MUESTRAS);
        long antesDisenos = cantidad(diseno, true, Recordatorio.DISENOS);

        var p = pedidoNuevo(5);
        var d = disenoService.asignar(new AsignarDisenoRequest(p.idPedido(), idEmpleadoPorEmail(DISENO)));
        assertThat(cantidad(diseno, true, Recordatorio.DISENOS)).isEqualTo(antesDisenos + 1);
        assertThat(cantidad(ventas, true, Recordatorio.DISENOS)).isZero(); // el asesor no diseña

        disenoService.iniciarTrabajo(d.idDiseno());
        disenoService.subirMuestra(d.idDiseno(), "https://drive.example/muestra.png");
        assertThat(cantidad(ventas, true, Recordatorio.MUESTRAS)).isEqualTo(antesMuestras + 1);
        var r = buscar(recordatorios.pendientes(ventas, true), Recordatorio.MUESTRAS).orElseThrow();
        assertThat(r.ruta()).isEqualTo("diseno");
        assertThat(r.titulo()).contains("por coordinar");
        // otro asesor no ve las muestras de los pedidos ajenos
        Integer otro = otroEmpleado("Asesor", "Ventas", "Asesora Dos", "asesora2@creconf.com");
        Integer usuarioOtro = jdbc.queryForObject("SELECT id_usuario FROM empleado WHERE id_empleado = ?", Integer.class, otro);
        assertThat(cantidad(usuarioOtro, true, Recordatorio.MUESTRAS)).isZero();

        disenoService.aprobar(d.idDiseno());
        assertThat(cantidad(ventas, true, Recordatorio.MUESTRAS)).isEqualTo(antesMuestras);
    }

    @Test
    void listasPorCargar_pagosPorVerificar_yCumpleanos() {
        Integer admin = idUsuarioPorEmail(ADMIN);
        // cumpleaños: por SQL ANTES de que JPA cargue al cliente en esta transaccion
        jdbc.update("UPDATE cliente SET fecha_nacimiento = ? WHERE id_cliente = ?",
                LocalDate.now(reloj).minusYears(30), idClientePorNombre("Carlos Medina"));
        long listas = cantidad(admin, false, Recordatorio.LISTAS);
        var p = pedidoNuevo(4);
        disenoAprobado(p.idPedido());
        pedidoService.cambiarEstado(p.idPedido(), EstadoPedido.COORDINANDO_LISTA);
        assertThat(cantidad(admin, false, Recordatorio.LISTAS)).isEqualTo(listas + 1);
        listaConfirmada(p.idPedido());
        assertThat(cantidad(admin, false, Recordatorio.LISTAS)).isEqualTo(listas);

        long pagos = cantidad(admin, false, Recordatorio.PAGOS_QR);
        jdbc.update("""
                INSERT INTO pago (id_pedido, monto_pagado, metodo_pago, nro_comprobante_qr, estado_confirmacion, tipo_pago)
                VALUES (?, 10, 'QR', 'QR-PRUEBA-39', 'Pendiente', 'Amortización del saldo')""", p.idPedido());
        var pago = buscar(recordatorios.pendientes(admin, false), Recordatorio.PAGOS_QR).orElseThrow();
        assertThat(pago.cantidad()).isEqualTo(pagos + 1);
        assertThat(pago.ruta()).isEqualTo("pagos-por-verificar");

        var cumple = buscar(recordatorios.pendientes(admin, false), Recordatorio.CUMPLEANOS).orElseThrow();
        assertThat(cumple.detalle()).contains("Carlos Medina");
        assertThat(cumple.ruta()).isEqualTo("clientes?cumple=hoy");
    }

    @Test
    void tallajesQueVencen_pasanAUrgentes_yVanPrimero() {
        Integer admin = idUsuarioPorEmail(ADMIN);
        salidas.registrar(new Salidas.Registrar("Tallaje", idClientePorNombre("Carlos Medina"), null,
                idEmpleadoPorEmail(PRODUCCION), null, null, LocalDate.now(reloj),
                List.of(new Salidas.Prenda(MoldeLista.HOMBRE, "M", "Conjunto", 1))), idUsuarioPorEmail(PRODUCCION));
        var hoy = buscar(recordatorios.pendientes(admin, false), Recordatorio.TALLAJES).orElseThrow();
        assertThat(hoy.detalle()).contains("vence hoy");
        assertThat(hoy.ruta()).isEqualTo("salidas");

        reloj.adelantar(Duration.ofDays(2));
        List<Recordatorio> todos = recordatorios.pendientes(admin, false);
        var vencido = buscar(todos, Recordatorio.TALLAJES).orElseThrow();
        assertThat(vencido.urgente()).isTrue();
        assertThat(vencido.detalle()).contains("vencida");
        // los urgentes van antes que los que no lo son
        int primeroNoUrgente = todos.indexOf(todos.stream().filter(r -> !r.urgente()).findFirst().orElse(null));
        assertThat(primeroNoUrgente == -1 || todos.indexOf(vencido) < primeroNoUrgente).isTrue();
    }

    @Test
    void listosSinRecoger_yPedidosSinCambioDeEstadoPorMasDe3Dias() {
        Integer admin = idUsuarioPorEmail(ADMIN);
        long sinRecoger = cantidad(admin, false, Recordatorio.SIN_RECOGER);
        var p = pedidoListoParaDespacho(1);
        despachos.programar(new ProgramarDespachoRequest(p.idPedido(), idUsuarioPorEmail(ALMACEN), TipoEntrega.RETIRO_ALMACEN,
                null, "Santa Cruz de la Sierra", null, ZonedDateTime.of(LocalDate.now(reloj).plusDays(1), LocalTime.NOON,
                        TiempoConfig.ZONA_BOLIVIA).toOffsetDateTime()));
        var r = buscar(recordatorios.pendientes(admin, false), Recordatorio.SIN_RECOGER).orElseThrow();
        assertThat(r.cantidad()).isEqualTo(sinRecoger + 1);
        assertThat(r.ruta()).isEqualTo("despachos?vista=SIN_RECOGER");
        assertThat(r.pantalla()).isEqualTo("despachos");

        long estancados = cantidad(admin, false, Recordatorio.ESTANCADOS);
        reloj.adelantar(Duration.ofDays(RecordatorioService.DIAS_SIN_CAMBIO + 1));
        assertThat(cantidad(admin, false, Recordatorio.ESTANCADOS)).isGreaterThan(estancados);
    }
}
