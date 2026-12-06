package com.creconf.backend.service;

import com.creconf.backend.IntegracionBase;
import com.creconf.backend.config.TiempoConfig;
import com.creconf.backend.dto.*;
import com.creconf.backend.dto.ReportesDto.VentaMensual;
import com.creconf.backend.entity.*;
import com.creconf.backend.exception.DuplicadoException;
import com.creconf.backend.exception.ReglaDeNegocioException;
import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZonedDateTime;
import java.time.temporal.IsoFields;
import java.time.temporal.TemporalAdjusters;
import java.util.List;

import static org.assertj.core.api.Assertions.*;

/** Ciclo 5: despacho, facturacion, cotizaciones y reportes del panel gerencial. */
class Ciclo5IT extends IntegracionBase {

    @Autowired DespachoService despachoService;
    @Autowired FacturaService facturaService;
    @Autowired CotizacionService cotizacionService;
    @Autowired ReporteService reporteService;
    @Autowired ReposicionService reposicionService;

    private Integer almacen() { return idUsuarioPorEmail(ALMACEN); }

    /** El proximo viernes a las 10:00 en Bolivia (siempre en el futuro: la prueba no caduca). */
    private OffsetDateTime viernes() {
        LocalDate dia = LocalDate.now(TiempoConfig.ZONA_BOLIVIA).with(TemporalAdjusters.next(DayOfWeek.FRIDAY));
        return ZonedDateTime.of(dia, LocalTime.of(10, 0), TiempoConfig.ZONA_BOLIVIA).toOffsetDateTime();
    }

    /** Formato que calcula la BD: 'Semana IW-IYYY' (semana ISO). */
    private static String semanaIso(OffsetDateTime f) {
        LocalDate d = f.atZoneSameInstant(TiempoConfig.ZONA_BOLIVIA).toLocalDate();
        return String.format("Semana %02d-%d", d.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR), d.get(IsoFields.WEEK_BASED_YEAR));
    }

    private ProgramarDespachoRequest delivery(Integer idPedido, OffsetDateTime cuando) {
        return new ProgramarDespachoRequest(idPedido, almacen(), TipoEntrega.DELIVERY_LOCAL, null,
                "Santa Cruz de la Sierra", "Av. Banzer 4to anillo", cuando);
    }

    // ------------------------------------------------------------------ despacho

    @Test
    void entregaCompleta_programarEnTransitoCobrarYEntregar() {
        var p = pedidoListoParaDespacho(10);
        var d = despachoService.programar(delivery(p.idPedido(), viernes()));
        assertThat(d.diaSemana()).isEqualTo("Viernes");        // en español (antes: 'Friday   ')
        assertThat(d.semanaAgenda()).isEqualTo(semanaIso(viernes()));
        assertThat(d.estadoDespacho()).isEqualTo(EstadoDespacho.PROGRAMADO);
        assertThat(d.nombreCliente()).isEqualTo("Carlos Medina");

        despachoService.marcarEnTransito(new Despachos.Salir(d.idAgenda(), "Juan (moto)", null));
        assertThatThrownBy(() -> despachoService.confirmarEntrega(new Despachos.Entregar(d.idAgenda(), "Delegado del club", null, null), almacen()))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("650.00 Bs"); // saldo del 50%

        pagarSaldo(p.idPedido());
        var entregado = despachoService.confirmarEntrega(new Despachos.Entregar(d.idAgenda(), "Delegado del club", null, "recibio el delegado del club"), almacen());
        assertThat(entregado.estadoDespacho()).isEqualTo(EstadoDespacho.ENTREGADO);
        assertThat(entregado.fechaEntregado()).isNotNull();
        assertThat(entregado.estadoPedido()).isEqualTo(EstadoPedido.ENTREGADO);
        assertThat(pedidoService.buscarPorId(p.idPedido()).estadoPedido()).isEqualTo(EstadoPedido.ENTREGADO);

        assertThatThrownBy(() -> despachoService.marcarObservado(d.idAgenda(), "x"))
                .isInstanceOf(ReglaDeNegocioException.class);
    }

    @Test
    void observadoYReprogramado() {
        var p = pedidoListoParaDespacho(1);
        var d = despachoService.programar(delivery(p.idPedido(), viernes()));
        despachoService.marcarEnTransito(new Despachos.Salir(d.idAgenda(), "Juan (moto)", null));
        var obs = despachoService.marcarObservado(d.idAgenda(), "no habia nadie");
        assertThat(obs.estadoDespacho()).isEqualTo(EstadoDespacho.OBSERVADO);

        var rep = despachoService.reprogramar(d.idAgenda(), viernes().plusDays(3), "cliente pidio el lunes");
        assertThat(rep.estadoDespacho()).isEqualTo(EstadoDespacho.PROGRAMADO);
        assertThat(rep.diaSemana()).isEqualTo("Lunes");
        assertThat(rep.semanaAgenda()).isEqualTo(semanaIso(viernes().plusDays(3)));
        assertThat(rep.observacionesFinales()).contains("no habia nadie").contains("cliente pidio el lunes");

        LocalDate lunes = viernes().plusDays(3).toLocalDate();
        assertThat(despachoService.agenda(lunes, lunes))
                .extracting(DespachoResponse::idAgenda).containsExactly(d.idAgenda());
        assertThat(despachoService.pendientes()).extracting(DespachoResponse::idAgenda).contains(d.idAgenda());
    }

    @Test
    void programar_validaEstadoDuplicadoReposicionesYDatosDeEnvio() {
        var enProduccion = pedidoListoParaCortar(1);
        assertThatThrownBy(() -> despachoService.programar(delivery(enProduccion.idPedido(), viernes())))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("no esta listo");

        var p = pedidoListoParaDespacho(3);
        assertThatThrownBy(() -> despachoService.programar(new ProgramarDespachoRequest(p.idPedido(), almacen(),
                TipoEntrega.ENVIO_NACIONAL, " ", "La Paz", "Calle 1", viernes())))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("empresa de transporte");

        Integer premium = jdbc.queryForObject("SELECT id_producto FROM producto WHERE nombre = 'Polera Premium'", Integer.class);
        var falla = reposicionService.registrar(new ReposicionRequest(p.idPedido(), premium,
                idEmpleadoPorEmail(PRODUCCION), "Producción", "Plancha", 1, "quemada", null, null));
        assertThatThrownBy(() -> despachoService.programar(delivery(p.idPedido(), viernes())))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("reposicion");
        reposicionService.cambiarEstado(falla.idReposicion(), EstadoReposicion.RECHAZADO);

        var retiro = despachoService.programar(new ProgramarDespachoRequest(p.idPedido(), almacen(),
                TipoEntrega.RETIRO_ALMACEN, null, "Santa Cruz de la Sierra", null, viernes()));
        assertThat(retiro.direccionDestino()).contains("almacén");
        assertThatThrownBy(() -> despachoService.marcarEnTransito(new Despachos.Salir(retiro.idAgenda(), "Juan (moto)", null)))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("no viaja");
        assertThatThrownBy(() -> despachoService.programar(delivery(p.idPedido(), viernes())))
                .isInstanceOf(DuplicadoException.class);
    }

    @Test
    void programarEnElPasado_seRechaza() {
        var p = pedidoListoParaDespacho(1);
        assertThatThrownBy(() -> despachoService.programar(delivery(p.idPedido(), OffsetDateTime.now().minusDays(1))))
                .isInstanceOf(ConstraintViolationException.class);
    }

    // ------------------------------------------------------------------ facturacion

    @Test
    void factura_exigePagoTotal_unaEmitidaPorPedido_yAnularPermiteCorregir() {
        var p = pedidoListoParaDespacho(10);
        var req = new EmitirFacturaRequest(p.idPedido(), "1234567", "Carlos Medina", null);
        assertThatThrownBy(() -> facturaService.emitir(req))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("pagado en su totalidad");

        pagarSaldo(p.idPedido());
        var f1 = facturaService.emitir(req);
        assertThat(f1.nroFactura()).startsWith("FAC-" + LocalDate.now().getYear() + "-");
        assertThat(f1.cuf()).startsWith("CUF-SIM-");
        assertThat(f1.montoTotal()).isEqualByComparingTo("1300");
        assertThat(f1.nitRazonSocial()).isEqualTo("1234567 - Carlos Medina");
        assertThatThrownBy(() -> facturaService.emitir(req)).isInstanceOf(DuplicadoException.class);

        var anulada = facturaService.anular(f1.idFactura(), "CI equivocado");
        assertThat(anulada.estado()).isEqualTo(EstadoFactura.ANULADA);
        assertThat(anulada.fechaAnulacion()).isNotNull();
        assertThatThrownBy(() -> facturaService.anular(f1.idFactura(), "otra vez"))
                .isInstanceOf(ReglaDeNegocioException.class);

        var f2 = facturaService.emitir(new EmitirFacturaRequest(p.idPedido(), "7654321", "Carlos Medina", null));
        assertThat(f2.estado()).isEqualTo(EstadoFactura.EMITIDA);
        assertThat(facturaService.listarPorPedido(p.idPedido()))
                .extracting(FacturaResponse::estado).containsExactly(EstadoFactura.EMITIDA, EstadoFactura.ANULADA);
    }

    @Test
    void anularSinMotivo_seRechaza() {
        assertThatThrownBy(() -> facturaService.anular(1, " ")).isInstanceOf(ConstraintViolationException.class);
    }

    // ------------------------------------------------------------------ cotizaciones

    @Test
    void cotizacion_usaLosMismosPreciosQueUnPedido() {
        var lineas = List.of(
                new DetallePedidoRequest(idVariante("Polera Premium", "M"), 20, null, null),
                new DetallePedidoRequest(idVariante("Short Estándar", "M"), 20, new BigDecimal("55"), null));
        var c = cotizacionService.cotizar(new CotizacionRequest(idClientePorNombre("Club Deportivo Oriente"),
                idEmpleadoPorEmail(VENTAS), lineas, "Personalizado", null));

        assertThat(c.nroProforma()).startsWith("PRO-" + LocalDate.now().getYear() + "-");
        assertThat(c.total()).isEqualByComparingTo("3700"); // 20x130 + 20x55
        assertThat(c.detalle()).contains("20 x Polera Premium M / Azul/Blanco a 130.00 Bs = 2600.00 Bs");
        assertThat(c.nombreAsesor()).isEqualTo("Ventas");

        var pedido = pedidoService.registrar(new PedidoRequest(null, c.idCliente(), c.idAsesor(), "Premium",
                LocalDate.now().plusDays(15), null, lineas, "Precio negociado en la proforma"));
        assertThat(pedido.totalPedido()).isEqualByComparingTo(c.total()); // proforma = pedido
        assertThat(pedido.motivoPrecio()).isEqualTo("Precio negociado en la proforma");

        assertThat(cotizacionService.listarPorCliente(c.idCliente())).extracting(CotizacionResponse::idCotizacion)
                .containsExactly(c.idCotizacion());
    }

    @Test
    void cotizacion_soloLaHaceUnAsesor() {
        assertThatThrownBy(() -> cotizacionService.cotizar(new CotizacionRequest(idClientePorNombre("Carlos Medina"),
                idEmpleadoPorEmail(DISENO),
                List.of(new DetallePedidoRequest(idVariante("Polera Premium", "M"), 1, null, null)), "Personalizado", null)))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("asesor");
    }

    // ------------------------------------------------------------------ reportes

    @Test
    void dashboard_reflejaLaOperacion() {
        var antes = reporteService.dashboard();

        var registrado = pedidoNuevo(2);                         // 260 Bs vendidos
        var qr = pagoService.registrar(new PagoRequest(registrado.idPedido(), new BigDecimal("100"), "QR", null, "QR-DASH", null));
        var cancelado = pedidoNuevo(1);
        pedidoService.cambiarEstado(cancelado.idPedido(), EstadoPedido.CANCELADO);

        var ahora = reporteService.dashboard();
        assertThat(ahora.pedidosPorEstado().get(EstadoPedido.REGISTRADO))
                .isEqualTo(antes.pedidosPorEstado().get(EstadoPedido.REGISTRADO) + 1);
        assertThat(ahora.pedidosPorEstado().get(EstadoPedido.CANCELADO))
                .isEqualTo(antes.pedidosPorEstado().get(EstadoPedido.CANCELADO) + 1);
        assertThat(ahora.ventasMes().subtract(antes.ventasMes())).isEqualByComparingTo("260"); // el cancelado no suma
        assertThat(ahora.saldoPorCobrar().subtract(antes.saldoPorCobrar())).isEqualByComparingTo("260");
        assertThat(ahora.pagosPorVerificar()).isEqualTo(antes.pagosPorVerificar() + 1);
        assertThat(ahora.insumosEnAlerta()).isGreaterThanOrEqualTo(2); // demo: algodon y tinta

        pagoService.verificar(qr.idPago(), idUsuarioPorEmail(ADMIN));
        var trasVerificar = reporteService.dashboard();
        assertThat(trasVerificar.cobradoMes().subtract(ahora.cobradoMes())).isEqualByComparingTo("100");
        assertThat(trasVerificar.saldoPorCobrar().subtract(ahora.saldoPorCobrar())).isEqualByComparingTo("-100");
    }

    @Test
    void reportes_ventasRankingProduccionYRentabilidad() {
        var p = pedidoListoParaDespacho(10);

        List<VentaMensual> ventas = reporteService.ventasMensuales(LocalDate.now().getYear());
        assertThat(ventas).hasSize(12);
        assertThat(ventas.stream().map(VentaMensual::totalVendido).reduce(BigDecimal.ZERO, BigDecimal::add))
                .isGreaterThanOrEqualTo(new BigDecimal("1300"));

        // Segundo asesor (creado en la prueba) con una venta menor: queda detras de Ventas
        Integer otroAsesor = otroEmpleado("Asesor", "Ventas", "Asesor de Prueba", "asesor.prueba@creconf.com");
        pedidoService.registrar(new PedidoRequest(null, idClientePorNombre("Club Deportivo Oriente"), otroAsesor,
                "Estándar", LocalDate.now().plusDays(20), null,
                List.of(new DetallePedidoRequest(idVariante("Polera Premium", "M"), 1, null, null))));
        assertThat(reporteService.rankingAsesores())
                .extracting(ReportesDto.RankingAsesor::asesor)
                .startsWith("Ventas")
                .containsSubsequence("Ventas", "Asesor de Prueba");

        var prod = reporteService.produccionPeriodo(LocalDate.now().minusDays(1), LocalDate.now());
        assertThat(prod).isNotEmpty();
        assertThat(prod.get(0).prendasProducidas()).isGreaterThanOrEqualTo(10);

        assertThat(reporteService.rentabilidadProductos(LocalDate.now().getYear()))
                .anySatisfy(r -> assertThat(r.producto()).isEqualTo("Polera Premium"));
        assertThat(reporteService.pedidosEstancados()).isNotNull();
    }
}
