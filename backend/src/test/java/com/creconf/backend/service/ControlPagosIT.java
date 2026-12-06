package com.creconf.backend.service;

import com.creconf.backend.IntegracionBase;
import com.creconf.backend.dto.ClienteRequest;
import com.creconf.backend.dto.DetallePedidoRequest;
import com.creconf.backend.dto.PagoRequest;
import com.creconf.backend.dto.PedidoRequest;
import com.creconf.backend.entity.EstadoConfirmacionPago;
import com.creconf.backend.exception.DuplicadoException;
import com.creconf.backend.exception.ReglaDeNegocioException;
import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * V28 — mejoras de la auditoria de seguridad: rastro de cada pago (quien registro, quien verifico o
 * rechazo y por que), separacion de funciones, rechazo tardio bloqueado, bitacora inalterable, precio
 * bajo catalogo con motivo y documentos de cliente sin duplicados por formato.
 */
class ControlPagosIT extends IntegracionBase {

    @Autowired
    ClienteService clientes;

    private Integer qrDeVentas(Integer idPedido, String comprobante) {
        return pagoService.registrar(new PagoRequest(idPedido, new BigDecimal("50"), "QR", null, comprobante, null),
                null, idUsuarioPorEmail(VENTAS)).idPago();
    }

    @Test
    void cadaPagoGuardaQuienLoRegistro_yQuedaEnLaBitacoraConSuAutor() {
        var p = pedidoNuevo(2);
        Integer ventas = idUsuarioPorEmail(VENTAS);
        var efectivo = pagoService.registrar(new PagoRequest(p.idPedido(), new BigDecimal("100"), "Efectivo", null, null,
                null), null, ventas);
        assertThat(efectivo.registradoPor()).isEqualTo("Ventas");
        assertThat(efectivo.verificadoPor()).isEqualTo("Ventas");
        assertThat(efectivo.fechaVerificacion()).isNotNull();

        Integer filas = jdbc.queryForObject("SELECT COUNT(*) FROM bitacora WHERE tabla_afectada = 'pago' "
                + "AND registro_afectado = ? AND id_usuario = ?", Integer.class, efectivo.idPago(), ventas);
        assertThat(filas).isEqualTo(1);
    }

    @Test
    void quienRegistraUnQrNoLoVerifica_otraPersonaSi() {
        var p = pedidoNuevo(2);
        Integer idPago = qrDeVentas(p.idPedido(), "QR-SOD-1");
        assertThatThrownBy(() -> pagoService.verificar(idPago, idUsuarioPorEmail(VENTAS)))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("otra persona");

        otroEmpleado("Asesor", "Ventas", "Asesora Revisora", "revisora.prueba@creconf.com");
        var v = pagoService.verificar(idPago, idUsuarioPorEmail("revisora.prueba@creconf.com"));
        assertThat(v.estadoConfirmacion()).isEqualTo(EstadoConfirmacionPago.VERIFICADO);
        assertThat(v.registradoPor()).isEqualTo("Ventas");
        assertThat(v.verificadoPor()).isEqualTo("Asesora Revisora");

        Integer filas = jdbc.queryForObject("SELECT COUNT(*) FROM bitacora WHERE tabla_afectada = 'pago' "
                + "AND registro_afectado = ? AND accion = 'UPDATE' AND id_usuario = ?", Integer.class, idPago,
                idUsuarioPorEmail("revisora.prueba@creconf.com"));
        assertThat(filas).isEqualTo(1);
    }

    @Test
    void elAdministradorPuedeVerificarAunqueLoHayaRegistrado() {
        var p = pedidoNuevo(2);
        Integer admin = idUsuarioPorEmail(ADMIN);
        Integer idPago = pagoService.registrar(new PagoRequest(p.idPedido(), new BigDecimal("50"), "QR", null, "QR-ADM-1",
                null), null, admin).idPago();
        assertThat(pagoService.verificar(idPago, admin).verificadoPor()).isEqualTo("Admin");
    }

    @Test
    void rechazarExigeMotivo_yLoGuardaConQuienRechazo() {
        var p = pedidoNuevo(2);
        Integer idPago = qrDeVentas(p.idPedido(), "QR-RECH-1");
        assertThatThrownBy(() -> pagoService.rechazar(idPago, idUsuarioPorEmail(ADMIN), " "))
                .isInstanceOf(ConstraintViolationException.class);
        var r = pagoService.rechazar(idPago, idUsuarioPorEmail(ADMIN), "El comprobante es de otro monto");
        assertThat(r.estadoConfirmacion()).isEqualTo(EstadoConfirmacionPago.RECHAZADO);
        assertThat(r.motivoRechazo()).isEqualTo("El comprobante es de otro monto");
        assertThat(r.verificadoPor()).isEqualTo("Admin");
    }

    @Test
    void unPagoVerificadoNoSeRechazaCuandoElPedidoYaSeProdujo() {
        var p = pedidoListoParaDespacho(1);
        var pago = pagoService.listarPorPedido(p.idPedido()).get(0);
        var saldoAntes = pedidoService.buscarPorId(p.idPedido()).saldoPendiente();
        assertThatThrownBy(() -> pagoService.rechazar(pago.idPago(), idUsuarioPorEmail(ADMIN), "error"))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("ya no se rechaza");
        assertThat(pedidoService.buscarPorId(p.idPedido()).saldoPendiente()).isEqualByComparingTo(saldoAntes);
    }

    @Test
    void laBitacoraNoSeModifica() {
        assertThatThrownBy(() -> jdbc.update("UPDATE bitacora SET accion = 'ALERTA'"))
                .hasMessageContaining("no se puede modificar");
    }

    @Test
    void laBitacoraNoSeBorra() {
        assertThatThrownBy(() -> jdbc.update("DELETE FROM bitacora"))
                .hasMessageContaining("no se puede modificar");
    }

    // ------------------------------------------------------------------ precio bajo catalogo

    private PedidoRequest pedidoConPrecio(String precio, String motivo) {
        return new PedidoRequest(null, idClientePorNombre("Carlos Medina"), idEmpleadoPorEmail(VENTAS), "Premium",
                LocalDate.now().plusDays(15), null,
                List.of(new DetallePedidoRequest(idVariante("Polera Premium", "M"), 10, new BigDecimal(precio), null)),
                motivo);
    }

    @Test
    void precioBajoCatalogo_exigeMotivo_yQuedaEnLaBitacora() {
        Integer ventas = idUsuarioPorEmail(VENTAS);
        assertThatThrownBy(() -> pedidoService.registrar(pedidoConPrecio("100", null), ventas))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("motivo del precio");

        var p = pedidoService.registrar(pedidoConPrecio("100", "Alianza con el club"), ventas);
        assertThat(p.motivoPrecio()).isEqualTo("Alianza con el club");
        Integer alertas = jdbc.queryForObject("SELECT COUNT(*) FROM bitacora WHERE tabla_afectada = 'pedido' "
                + "AND registro_afectado = ? AND accion = 'ALERTA' AND id_usuario = ?", Integer.class, p.idPedido(), ventas);
        assertThat(alertas).isEqualTo(1);

        // a precio de catalogo o mas no hace falta motivo (y no se guarda)
        assertThat(pedidoService.registrar(pedidoConPrecio("130", "x"), ventas).motivoPrecio()).isNull();
    }

    @Test
    void precioCero_soloElAdministrador() {
        assertThatThrownBy(() -> pedidoService.registrar(pedidoConPrecio("0", "Cortesía"), idUsuarioPorEmail(VENTAS)))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("Solo el Administrador");
        assertThat(pedidoService.registrar(pedidoConPrecio("0", "Cortesía por aniversario"), idUsuarioPorEmail(ADMIN))
                .totalPedido()).isEqualByComparingTo("0");
    }

    // ------------------------------------------------------------------ clientes

    @Test
    void elDocumentoNoSeDuplicaPorEspaciosPuntosOGuiones() {
        String base = "77" + (System.nanoTime() % 100000);
        clientes.registrar(new ClienteRequest("Cliente Doc A", null, base + " SC", "Santa Cruz de la Sierra", null),
                idUsuarioPorEmail(VENTAS));
        assertThatThrownBy(() -> clientes.registrar(new ClienteRequest("Cliente Doc B", null, " " + base + "-sc ",
                "Santa Cruz de la Sierra", null), idUsuarioPorEmail(VENTAS)))
                .isInstanceOf(DuplicadoException.class);
        // con otra extension es otro documento
        assertThat(clientes.registrar(new ClienteRequest("Cliente Doc C", null, base + " LP", "La Paz", null),
                idUsuarioPorEmail(VENTAS)).nroDocumento()).isEqualTo(base + " LP");
    }
}
