package com.creconf.backend.service;

import com.creconf.backend.IntegracionBase;
import com.creconf.backend.dto.DetallePedidoRequest;
import com.creconf.backend.dto.PagoRequest;
import com.creconf.backend.dto.PedidoRequest;
import com.creconf.backend.dto.PedidoResponse;
import com.creconf.backend.entity.EstadoConfirmacionPago;
import com.creconf.backend.entity.EstadoPago;
import com.creconf.backend.entity.TipoPago;
import com.creconf.backend.entity.EstadoPedido;
import com.creconf.backend.exception.DuplicadoException;
import com.creconf.backend.exception.ReglaDeNegocioException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.*;

class PagoServiceIT extends IntegracionBase {


    private Integer idPedido; // 1000 Bs

    @BeforeEach
    void pedidoDe1000() {
        PedidoResponse p = pedidoService.registrar(new PedidoRequest(null, idClientePorNombre("Club Deportivo Oriente"),
                idEmpleadoPorEmail(VENTAS), "Estándar", LocalDate.now().plusDays(10), null,
                List.of(new DetallePedidoRequest(idVariante("Polera Estándar", "S"), 10, new BigDecimal("100"), null))));
        idPedido = p.idPedido();
    }

    private PagoRequest efectivo(String monto) {
        return new PagoRequest(idPedido, new BigDecimal(monto), "Efectivo", null, null, null);
    }

    private PagoRequest qr(String monto, String comprobante) {
        return new PagoRequest(idPedido, new BigDecimal(monto), "QR", null, comprobante, null);
    }

    @Test
    void efectivo_entraVerificadoYSeAplicaAlInstante() {
        var r = pagoService.registrar(efectivo("300"));
        assertThat(r.estadoConfirmacion()).isEqualTo(EstadoConfirmacionPago.VERIFICADO);
        assertThat(r.tipoPago()).isEqualTo(TipoPago.ANTICIPO_DISENO);
        assertThat(r.saldoPendientePedido()).isEqualByComparingTo("700");
        assertThat(r.estadoPagoPedido()).isEqualTo(EstadoPago.PENDIENTE); // 30% < 50%
        assertThat(r.fechaPago()).isNotNull();
    }

    @Test
    void qr_quedaPendienteYSoloCuentaAlVerificar() {
        var r = pagoService.registrar(qr("600", " QR-777 "));
        assertThat(r.estadoConfirmacion()).isEqualTo(EstadoConfirmacionPago.PENDIENTE);
        assertThat(r.nroComprobanteQr()).isEqualTo("QR-777");
        assertThat(r.saldoPendientePedido()).isEqualByComparingTo("1000");

        assertThat(pagoService.listarPendientesDeVerificacion(PageRequest.of(0, 50)).getContent())
                .extracting(x -> x.idPago()).contains(r.idPago());

        var v = pagoService.verificar(r.idPago(), idUsuarioPorEmail(ADMIN));
        assertThat(v.estadoConfirmacion()).isEqualTo(EstadoConfirmacionPago.VERIFICADO);
        assertThat(v.saldoPendientePedido()).isEqualByComparingTo("400");
        assertThat(v.estadoPagoPedido()).isEqualTo(EstadoPago.ANTICIPO_50);
    }

    @Test
    void noSePuedePagarMasDeLoQueFalta_contandoLosQrEnVerificacion() {
        pagoService.registrar(qr("600", "QR-A"));
        assertThatThrownBy(() -> pagoService.registrar(efectivo("500")))
                .isInstanceOf(ReglaDeNegocioException.class)
                .hasMessageContaining("400.00 Bs")
                .hasMessageContaining("600.00 Bs ya estan en verificacion");
    }

    @Test
    void qr_exigeComprobanteYNoAdmiteDuplicados() {
        assertThatThrownBy(() -> pagoService.registrar(qr("100", "  ")))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("obligatorio");

        var primero = pagoService.registrar(qr("100", "QR-DUP"));
        assertThatThrownBy(() -> pagoService.registrar(qr("100", "QR-DUP")))
                .isInstanceOf(DuplicadoException.class);

        // si el primero se rechaza, el mismo comprobante se puede volver a cargar bien
        pagoService.rechazar(primero.idPago(), idUsuarioPorEmail(ADMIN), "Comprobante no válido");
        assertThat(pagoService.registrar(qr("100", "QR-DUP")).estadoConfirmacion())
                .isEqualTo(EstadoConfirmacionPago.PENDIENTE);
    }

    @Test
    void rechazarUnPagoVerificado_loDescuentaDelPedido() {
        var p = pagoService.registrar(efectivo("600"));
        assertThat(p.estadoPagoPedido()).isEqualTo(EstadoPago.ANTICIPO_50);

        var r = pagoService.rechazar(p.idPago(), idUsuarioPorEmail(ADMIN), "Comprobante no válido");
        assertThat(r.saldoPendientePedido()).isEqualByComparingTo("1000");
        assertThat(r.estadoPagoPedido()).isEqualTo(EstadoPago.PENDIENTE);

        assertThatThrownBy(() -> pagoService.rechazar(p.idPago(), idUsuarioPorEmail(ADMIN), "Comprobante no válido"))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("ya estaba rechazado");
    }

    @Test
    void tipoDePago_seDeduceSolo() {
        assertThat(pagoService.registrar(efectivo("400")).tipoPago()).isEqualTo(TipoPago.ANTICIPO_DISENO);
        assertThat(pagoService.registrar(efectivo("100")).tipoPago()).isEqualTo(TipoPago.ANTICIPO_50); // 400 + 100 = 50%
        var ultimo = pagoService.registrar(efectivo("500"));
        assertThat(ultimo.tipoPago()).isEqualTo(TipoPago.CANCELACION_SALDO);
        assertThat(ultimo.estadoPagoPedido()).isEqualTo(EstadoPago.PAGADO_TOTAL);
        assertThat(ultimo.saldoPendientePedido()).isEqualByComparingTo("0");

        assertThat(pagoService.listarPorPedido(idPedido)).hasSize(3);
    }

    @Test
    void pagoUnicoPorElTotal_esPagoTotal() {
        assertThat(pagoService.registrar(efectivo("1000")).tipoPago()).isEqualTo(TipoPago.PAGO_TOTAL);
    }

    @Test
    void pedidoCancelado_noAdmitePagos() {
        pedidoService.cambiarEstado(idPedido, EstadoPedido.CANCELADO);
        assertThatThrownBy(() -> pagoService.registrar(efectivo("10")))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("cancelado");
    }

    @Test
    void invarianteDeLaBd_anticipoEsLaSumaDePagosVerificados() {
        pagoService.registrar(efectivo("200"));
        var qr = pagoService.registrar(qr("300", "QR-INV"));
        pagoService.verificar(qr.idPago(), idUsuarioPorEmail(ADMIN));
        pagoService.registrar(qr("100", "QR-INV-2")); // queda pendiente

        BigDecimal anticipo = jdbc.queryForObject("SELECT monto_anticipo FROM pedido WHERE id_pedido = ?", BigDecimal.class, idPedido);
        BigDecimal verificados = jdbc.queryForObject(
                "SELECT SUM(monto_pagado) FROM pago WHERE id_pedido = ? AND estado_confirmacion = 'Verificado'",
                BigDecimal.class, idPedido);
        assertThat(anticipo).isEqualByComparingTo(verificados).isEqualByComparingTo("500");
    }
}
