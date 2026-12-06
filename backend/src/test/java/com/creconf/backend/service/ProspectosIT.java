package com.creconf.backend.service;

import com.creconf.backend.IntegracionBase;
import com.creconf.backend.dto.ClienteRequest;
import com.creconf.backend.dto.DetallePedidoRequest;
import com.creconf.backend.dto.PagoRequest;
import com.creconf.backend.dto.PedidoResponse;
import com.creconf.backend.dto.PedidoResumenResponse;
import com.creconf.backend.dto.Prospectos;
import com.creconf.backend.entity.EstadoPago;
import com.creconf.backend.entity.EstadoPedido;
import com.creconf.backend.entity.TipoPago;
import com.creconf.backend.exception.ReglaDeNegocioException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * V28 — flujo que pidio el cliente: "nuevo cliente" con su primer deposito (anticipo de diseño), que
 * NO es un pedido confirmado; solo al aprobar el diseño y confirmar se vuelve pedido (PED-…).
 */
class ProspectosIT extends IntegracionBase {

    @Autowired
    ProspectoService prospectos;

    private Prospectos.Nuevo datos(Integer idCliente) {
        return new Prospectos.Nuevo(idCliente, idEmpleadoPorEmail(VENTAS), "Premium", LocalDate.now().plusDays(30),
                "Uniformes del club, azul y blanco");
    }

    private static Prospectos.Deposito deposito(String monto) {
        return new Prospectos.Deposito(new BigDecimal(monto), "Efectivo", null, "Primer depósito");
    }

    private PedidoResponse prospectoDeCarlos(String monto) {
        return prospectos.nuevo(datos(idClientePorNombre("Carlos Medina")), deposito(monto), null, idUsuarioPorEmail(VENTAS));
    }

    private Prospectos.Confirmar confirmacion(int poleras) {
        return new Prospectos.Confirmar("Premium", LocalDate.now().plusDays(20),
                List.of(new DetallePedidoRequest(idVariante("Polera Premium", "M"), poleras, null, null)), null, null);
    }

    @Test
    void nuevoClienteConDeposito_registraClienteProspectoYAnticipo_sinSerPedido() {
        PedidoResponse p = prospectos.nuevoCliente(
                new ClienteRequest("Club Prueba Prospecto", "70000000", "PRUEBA-PRO-1", "Santa Cruz de la Sierra", null),
                datos(null), deposito("100"), null, idUsuarioPorEmail(VENTAS));

        assertThat(p.esProspecto()).isTrue();
        assertThat(p.nroHoja()).startsWith("PRO-" + LocalDate.now().getYear() + "-").isEqualTo(p.nroProspecto());
        assertThat(p.nombreCliente()).isEqualTo("Club Prueba Prospecto");
        assertThat(p.totalPedido()).isEqualByComparingTo("0");
        assertThat(p.prendasAEntregar()).isZero();
        assertThat(p.montoAnticipo()).isEqualByComparingTo("100");
        assertThat(p.estadoPago()).isEqualTo(EstadoPago.PENDIENTE);
        assertThat(p.estadoPedido()).isEqualTo(EstadoPedido.REGISTRADO);
        assertThat(p.atrasado()).isFalse();

        var pagos = pagoService.listarPorPedido(p.idPedido());
        assertThat(pagos).singleElement().satisfies(x -> {
            assertThat(x.tipoPago()).isEqualTo(TipoPago.ANTICIPO_DISENO);
            assertThat(x.porcentajeDelTotal()).isNull();
            assertThat(x.registradoPor()).isEqualTo("Ventas");
            assertThat(x.verificadoPor()).isEqualTo("Ventas"); // efectivo: lo recibio en mano
            assertThat(x.deProspecto()).isTrue();
        });

        // No aparece entre los pedidos (ni en reportes), si entre los prospectos
        assertThat(pedidoService.buscar(null, null, false, PageRequest.of(0, 500)).stream()
                .map(PedidoResumenResponse::idPedido)).doesNotContain(p.idPedido());
        assertThat(pedidoService.prospectos(false, PageRequest.of(0, 500)).stream()
                .map(PedidoResumenResponse::idPedido)).contains(p.idPedido());
    }

    @Test
    void seConfirmaSoloConElDisenoAprobado_yElAnticipoDeDisenoCuentaParaEl50() {
        PedidoResponse p = prospectoDeCarlos("100");
        Integer ventas = idUsuarioPorEmail(VENTAS);

        assertThatThrownBy(() -> pedidoService.confirmarProspecto(p.idPedido(), confirmacion(10), ventas))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("aprueba el diseño");

        disenoAprobado(p.idPedido());
        assertThatThrownBy(() -> pedidoService.cambiarEstado(p.idPedido(), EstadoPedido.COORDINANDO_LISTA))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("Confirmar pedido");

        PedidoResponse c = pedidoService.confirmarProspecto(p.idPedido(), confirmacion(10), ventas);
        assertThat(c.esProspecto()).isFalse();
        assertThat(c.nroHoja()).startsWith("PED-" + LocalDate.now().getYear() + "-");
        assertThat(c.nroProspecto()).isEqualTo(p.nroHoja()); // el codigo del prospecto se conserva
        assertThat(c.estadoPedido()).isEqualTo(EstadoPedido.COORDINANDO_LISTA);
        assertThat(c.totalPedido()).isEqualByComparingTo("1300");   // 10 x 130 de catalogo
        assertThat(c.montoAnticipo()).isEqualByComparingTo("100");
        assertThat(c.saldoPendiente()).isEqualByComparingTo("1200");
        assertThat(c.estadoPago()).isEqualTo(EstadoPago.PENDIENTE);
        assertThat(c.fechaConfirmacion()).isNotNull();

        // 100 de diseño + 550 = 650 = 50% -> "Anticipo del 50%"
        assertThat(pagoService.tipoSugerido(c.idPedido(), new BigDecimal("550"))).isEqualTo(TipoPago.ANTICIPO_50);
        var pago = pagoService.registrar(new PagoRequest(c.idPedido(), new BigDecimal("550"), "Efectivo", null, null, null),
                null, ventas);
        assertThat(pago.estadoPagoPedido()).isEqualTo(EstadoPago.ANTICIPO_50);
        assertThat(pago.porcentajeDelTotal()).isEqualByComparingTo("42.31");
    }

    @Test
    void confirmar_exigeQueElTotalCubraLoYaPagado() {
        PedidoResponse p = prospectoDeCarlos("500");
        disenoAprobado(p.idPedido());
        assertThatThrownBy(() -> pedidoService.confirmarProspecto(p.idPedido(), confirmacion(1), idUsuarioPorEmail(VENTAS)))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("menor que lo que el cliente ya pagó");
    }

    @Test
    void elPagoDeUnProspectoEsSiempreAnticipoDeDiseno_sinTope() {
        PedidoResponse p = prospectoDeCarlos("100");
        assertThat(pagoService.tipoSugerido(p.idPedido(), new BigDecimal("5000"))).isEqualTo(TipoPago.ANTICIPO_DISENO);
        assertThatThrownBy(() -> pagoService.registrar(new PagoRequest(p.idPedido(), new BigDecimal("50"), "Efectivo",
                TipoPago.PAGO_TOTAL, null, null), null, idUsuarioPorEmail(VENTAS)))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("Anticipo de diseño");
        var qr = pagoService.registrar(new PagoRequest(p.idPedido(), new BigDecimal("2000"), "QR", null, "QR-PRO-1", null),
                null, idUsuarioPorEmail(VENTAS));
        assertThat(qr.tipoPago()).isEqualTo(TipoPago.ANTICIPO_DISENO);
        assertThat(qr.estadoPagoPedido()).isEqualTo(EstadoPago.PENDIENTE);
    }

    @Test
    void descartar_loCancelaConElMotivo_yYaNoAdmitePagos() {
        PedidoResponse p = prospectoDeCarlos("100");
        PedidoResponse d = pedidoService.descartarProspecto(p.idPedido(), "Eligió otra empresa", idUsuarioPorEmail(VENTAS));
        assertThat(d.estadoPedido()).isEqualTo(EstadoPedido.CANCELADO);
        assertThat(d.observaciones()).contains("Descartado: Eligió otra empresa");
        assertThat(d.montoAnticipo()).isEqualByComparingTo("100"); // el anticipo queda registrado

        assertThatThrownBy(() -> pagoService.registrar(new PagoRequest(p.idPedido(), BigDecimal.TEN, "Efectivo", null,
                null, null), null, idUsuarioPorEmail(VENTAS))).isInstanceOf(ReglaDeNegocioException.class);
        assertThat(pedidoService.prospectos(false, PageRequest.of(0, 500)).stream()
                .map(PedidoResumenResponse::idPedido)).doesNotContain(p.idPedido());
        assertThat(pedidoService.prospectos(true, PageRequest.of(0, 500)).stream()
                .map(PedidoResumenResponse::idPedido)).contains(p.idPedido());
    }

    @Test
    void unPedidoConfirmadoNoSeDescarta_niVuelveAProspecto() {
        PedidoResponse pedido = pedidoNuevo(2);
        assertThatThrownBy(() -> pedidoService.descartarProspecto(pedido.idPedido(), "x", idUsuarioPorEmail(VENTAS)))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("ya está confirmado");
        assertThatThrownBy(() -> jdbc.update("UPDATE pedido SET confirmado = false WHERE id_pedido = ?", pedido.idPedido()))
                .hasMessageContaining("no vuelve a ser prospecto");
    }

    @Test
    void elCodigoDeProspectoNoSeRepiteAunqueSeConfirme() {
        PedidoResponse primero = prospectoDeCarlos("100");
        disenoAprobado(primero.idPedido());
        pedidoService.confirmarProspecto(primero.idPedido(), confirmacion(10), idUsuarioPorEmail(VENTAS));

        PedidoResponse segundo = prospectoDeCarlos("100");
        assertThat(segundo.nroProspecto()).isNotEqualTo(primero.nroProspecto());
    }
}
