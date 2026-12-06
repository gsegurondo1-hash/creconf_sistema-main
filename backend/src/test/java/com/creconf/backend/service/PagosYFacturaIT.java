package com.creconf.backend.service;

import com.creconf.backend.IntegracionBase;
import com.creconf.backend.dto.Archivos;
import com.creconf.backend.dto.DetallePedidoRequest;
import com.creconf.backend.dto.EmitirFacturaRequest;
import com.creconf.backend.dto.PagoRequest;
import com.creconf.backend.dto.PagoResponse;
import com.creconf.backend.dto.PedidoRequest;
import com.creconf.backend.entity.TipoPago;
import com.creconf.backend.exception.RecursoNoEncontradoException;
import com.creconf.backend.exception.ReglaDeNegocioException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Fase 3.2 (V18): 6 tipos de pago, % del total, detalle, comprobante como imagen y descripcion de la factura. */
class PagosYFacturaIT extends IntegracionBase {

    /** PNG minimo valido (1 x 1 px). */
    static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0x0D, 'I', 'H', 'D', 'R'};

    @Autowired FacturaService facturaService;

    private Integer idPedido; // 1000 Bs

    @BeforeEach
    void pedidoDe1000() {
        idPedido = pedidoService.registrar(new PedidoRequest(null, idClientePorNombre("Club Deportivo Oriente"),
                idEmpleadoPorEmail(VENTAS), "Estándar", LocalDate.now().plusDays(10), null,
                List.of(new DetallePedidoRequest(idVariante("Polera Estándar", "S"), 10, new BigDecimal("100"), null))))
                .idPedido();
    }

    private PagoResponse pagar(String monto, TipoPago tipo) {
        return pagoService.registrar(new PagoRequest(idPedido, new BigDecimal(monto), "Efectivo", tipo, null, null));
    }

    @Test
    void anticipoDiseno_luegoAnticipo50_yCancelacion() {
        assertThat(pagar("200", TipoPago.ANTICIPO_DISENO).porcentajeDelTotal()).isEqualByComparingTo("20");
        assertThat(pagar("300", TipoPago.ANTICIPO_50).tipoPago()).isEqualTo(TipoPago.ANTICIPO_50);
        var ultimo = pagar("500", TipoPago.CANCELACION_SALDO);
        assertThat(ultimo.porcentajeDelTotal()).isEqualByComparingTo("50");
        assertThat(ultimo.saldoPendientePedido()).isEqualByComparingTo("0");
    }

    @Test
    void anticipoSuperiorAl50_yAmortizacion() {
        assertThat(pagar("700", TipoPago.ANTICIPO_SUPERIOR_50).porcentajeDelTotal()).isEqualByComparingTo("70");
        assertThat(pagar("100", TipoPago.AMORTIZACION).tipoPago()).isEqualTo(TipoPago.AMORTIZACION);
        assertThat(pagoService.tipoSugerido(idPedido, new BigDecimal("200"))).isEqualTo(TipoPago.CANCELACION_SALDO);
    }

    @Test
    void tipoQueNoCalza_seRechazaConElCorrecto() {
        assertThatThrownBy(() -> pagar("300", TipoPago.PAGO_TOTAL))
                .isInstanceOf(ReglaDeNegocioException.class)
                .hasMessageContaining("Pago total").hasMessageContaining("Anticipo de diseño");
        assertThatThrownBy(() -> pagar("600", TipoPago.ANTICIPO_50))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("Anticipo superior al 50%");
        assertThatThrownBy(() -> pagar("100", TipoPago.AMORTIZACION))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("primer pago");
        pagar("100", null);
        assertThatThrownBy(() -> pagar("900", TipoPago.AMORTIZACION))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("Cancelación del saldo restante");
    }

    @Test
    void sinTipo_seSugiereSolo_yNoSePagaMasQueElSaldo() {
        assertThat(pagoService.tipoSugerido(idPedido, new BigDecimal("500"))).isEqualTo(TipoPago.ANTICIPO_50);
        assertThat(pagar("1000", null).tipoPago()).isEqualTo(TipoPago.PAGO_TOTAL);
        assertThatThrownBy(() -> pagar("1", null)).isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("supera");
    }

    @Test
    void qr_conDetalleYComprobanteImagen_quedaPendienteYSeVe() {
        var r = pagoService.registrar(
                new PagoRequest(idPedido, new BigDecimal("500"), "QR", TipoPago.ANTICIPO_50, "QR-IMG-1", "  Pagó la tesorera del club  "),
                new Archivos.Subido("comprobante.png", "image/png", PNG), idUsuarioPorEmail(VENTAS));

        assertThat(r.detalle()).isEqualTo("Pagó la tesorera del club");
        assertThat(r.tieneComprobante()).isTrue();
        assertThat(r.estadoConfirmacion().getValorBd()).isEqualTo("Pendiente");
        var imagen = pagoService.comprobante(r.idPago());
        assertThat(imagen.tipoMime()).isEqualTo("image/png");
        assertThat(imagen.datos()).isEqualTo(PNG);
        assertThat(jdbc.queryForObject("SELECT subido_por FROM archivo WHERE id_archivo = ?", Integer.class, r.idArchivoComprobante()))
                .isEqualTo(idUsuarioPorEmail(VENTAS));
    }

    @Test
    void comprobante_soloImagenes_yHasta10MB() {
        var texto = new Archivos.Subido("comprobante.png", "image/png", "no soy una imagen".getBytes());
        assertThatThrownBy(() -> pagoService.registrar(
                new PagoRequest(idPedido, new BigDecimal("100"), "Efectivo", null, null, null), texto, null))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("PNG, JPG o WebP");

        byte[] grande = new byte[10 * 1024 * 1024 + 1];
        System.arraycopy(PNG, 0, grande, 0, PNG.length);
        assertThatThrownBy(() -> pagoService.registrar(
                new PagoRequest(idPedido, new BigDecimal("100"), "Efectivo", null, null, null),
                new Archivos.Subido("enorme.png", "image/png", grande), null))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("máximo es 10 MB");
    }

    @Test
    void pagoSinImagen_noTieneComprobante() {
        var r = pagar("100", null);
        assertThat(r.tieneComprobante()).isFalse();
        assertThatThrownBy(() -> pagoService.comprobante(r.idPago())).isInstanceOf(RecursoNoEncontradoException.class);
    }

    @Test
    void factura_conDescripcion_oLaDePorDefecto() {
        pagar("1000", TipoPago.PAGO_TOTAL);
        var hoja = pedidoService.buscarPorId(idPedido).nroHoja();

        var f = facturaService.emitir(new EmitirFacturaRequest(idPedido, "1234567", "Club Deportivo Oriente", null));
        assertThat(f.descripcion()).isEqualTo("Confección de uniformes deportivos según pedido " + hoja);

        facturaService.anular(f.idFactura(), "Corregir la descripción");
        var f2 = facturaService.emitir(new EmitirFacturaRequest(idPedido, "1234567", "Club Deportivo Oriente",
                " 25 conjuntos deportivos sublimados talla S-XL "));
        assertThat(f2.descripcion()).isEqualTo("25 conjuntos deportivos sublimados talla S-XL");
    }
}
