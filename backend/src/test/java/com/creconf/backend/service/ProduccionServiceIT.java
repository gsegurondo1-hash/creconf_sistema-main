package com.creconf.backend.service;

import com.creconf.backend.IntegracionBase;
import com.creconf.backend.dto.*;
import com.creconf.backend.entity.*;
import com.creconf.backend.exception.ReglaDeNegocioException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.*;

class ProduccionServiceIT extends IntegracionBase {

    @Autowired ReposicionService reposicionService;

    private Integer produccion() { return idEmpleadoPorEmail(PRODUCCION); }

    private Integer idProducto(String nombre) {
        return jdbc.queryForObject("SELECT id_producto FROM producto WHERE nombre = ?", Integer.class, nombre);
    }

    private EtapaResponse iniciar(Integer idPedido, EtapaProduccion etapa) {
        return produccionService.iniciarEtapa(new IniciarEtapaRequest(idPedido, etapa, produccion(), null));
    }

    private EtapaResponse hacer(Integer idPedido, EtapaProduccion etapa) {
        return produccionService.completarEtapa(iniciar(idPedido, etapa).idSeguimiento(), null);
    }

    @Test
    void lineaCompleta_elPedidoQuedaListoSoloAlTerminarLasCinco() {
        var p = pedidoListoParaCortar(10);

        var corte = iniciar(p.idPedido(), EtapaProduccion.CORTE);
        assertThat(corte.estadoPedido()).isEqualTo(EstadoPedido.EN_PRODUCCION);
        assertThat(corte.nombreResponsable()).isEqualTo("Producción");
        assertThat(corte.fechaInicio()).isNotNull();

        var corteOk = produccionService.completarEtapa(corte.idSeguimiento(), "sin novedad");
        assertThat(corteOk.estadoEtapa()).isEqualTo(EstadoEtapa.COMPLETADO);
        assertThat(corteOk.fechaFin()).isNotNull();          // BD
        assertThat(corteOk.horasReales()).isNotNull();       // BD
        assertThat(corteOk.estadoPedido()).isEqualTo(EstadoPedido.EN_PRODUCCION); // antes de V8: Listo para Despacho

        hacer(p.idPedido(), EtapaProduccion.IMPRESION);
        hacer(p.idPedido(), EtapaProduccion.CONFECCION);
        hacer(p.idPedido(), EtapaProduccion.PLANCHA);
        var avance = produccionService.avance(p.idPedido());
        assertThat(avance.etapasCompletadas()).isEqualTo(4);
        assertThat(avance.porcentajeAvance()).isEqualByComparingTo("80");
        assertThat(avance.siguienteEtapa()).isEqualTo(EtapaProduccion.TERMINADO);
        assertThat(avance.estadoPedido()).isEqualTo(EstadoPedido.EN_PRODUCCION);

        var fin = hacer(p.idPedido(), EtapaProduccion.TERMINADO);
        assertThat(fin.estadoPedido()).isEqualTo(EstadoPedido.LISTO_PARA_DESPACHO);

        var avanceFinal = produccionService.avance(p.idPedido());
        assertThat(avanceFinal.porcentajeAvance()).isEqualByComparingTo("100");
        assertThat(avanceFinal.siguienteEtapa()).isNull();
        assertThat(avanceFinal.etapas()).extracting(EtapaResponse::etapa).containsExactly(EtapaProduccion.values());

        Integer stockInventado = jdbc.queryForObject(
                "SELECT COUNT(*) FROM stock_producto WHERE id_pedido_origen = ?", Integer.class, p.idPedido());
        assertThat(stockInventado).isZero(); // antes de V8 se creaba un 5% ficticio
    }

    @Test
    void corteExigeListaCoordinadaY50PorCiento() {
        var sinLista = pedidoNuevo(2);
        disenoAprobado(sinLista.idPedido());
        assertThatThrownBy(() -> iniciar(sinLista.idPedido(), EtapaProduccion.CORTE))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("lista coordinada");

        pedidoService.cambiarEstado(sinLista.idPedido(), EstadoPedido.COORDINANDO_LISTA);
        assertThatThrownBy(() -> iniciar(sinLista.idPedido(), EtapaProduccion.CORTE))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("lista confirmada");
        listaConfirmada(sinLista.idPedido());
        pagoService.registrar(new PagoRequest(sinLista.idPedido(), new BigDecimal("100"), "Efectivo", null, null, null)); // 38%
        assertThatThrownBy(() -> iniciar(sinLista.idPedido(), EtapaProduccion.CORTE))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("50%").hasMessageContaining("38.46%");

        pagoService.registrar(new PagoRequest(sinLista.idPedido(), new BigDecimal("30"), "Efectivo", null, null, null)); // 50%
        assertThat(iniciar(sinLista.idPedido(), EtapaProduccion.CORTE).estadoPedido()).isEqualTo(EstadoPedido.EN_PRODUCCION);
    }

    @Test
    void noSeSaltanEtapasNiSeRepiten() {
        var p = pedidoListoParaCortar(2);
        var corte = iniciar(p.idPedido(), EtapaProduccion.CORTE);

        assertThatThrownBy(() -> iniciar(p.idPedido(), EtapaProduccion.IMPRESION))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("primero hay que completar Corte");
        assertThatThrownBy(() -> iniciar(p.idPedido(), EtapaProduccion.CORTE))
                .isInstanceOf(ReglaDeNegocioException.class);

        produccionService.completarEtapa(corte.idSeguimiento(), null);
        assertThatThrownBy(() -> produccionService.completarEtapa(corte.idSeguimiento(), null))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("ya estaba completada");
        assertThatThrownBy(() -> iniciar(p.idPedido(), EtapaProduccion.CORTE))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("reposicion");
    }

    @Test
    void soloPersonalDeProduccionEsResponsable() {
        var p = pedidoListoParaCortar(1);
        assertThatThrownBy(() -> produccionService.iniciarEtapa(new IniciarEtapaRequest(
                p.idPedido(), EtapaProduccion.CORTE, idEmpleadoPorEmail(VENTAS), null)))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("Ventas");
    }

    @Test
    void tableroMuestraLasEtapasAbiertas() {
        var p = pedidoListoParaCortar(1);
        var corte = iniciar(p.idPedido(), EtapaProduccion.CORTE);
        assertThat(produccionService.etapasEnCurso()).extracting(EtapaResponse::idSeguimiento).contains(corte.idSeguimiento());
        assertThat(produccionService.avance(p.idPedido()).etapaEnCurso()).isEqualTo(EtapaProduccion.CORTE);
    }

    // ------------------------------------------------------------------ reposiciones

    private ReposicionRequest falla(Integer idPedido, int cantidad) {
        return new ReposicionRequest(idPedido, idProducto("Polera Premium"), produccion(), "Producción", "Impresión",
                cantidad, "estampado corrido", null, new BigDecimal("45"));
    }

    @Test
    void reposicionAbierta_impideDarPorTerminadoElPedido() {
        var p = pedidoListoParaCortar(10);
        for (EtapaProduccion e : List.of(EtapaProduccion.CORTE, EtapaProduccion.IMPRESION,
                EtapaProduccion.CONFECCION, EtapaProduccion.PLANCHA)) {
            hacer(p.idPedido(), e);
        }
        var r = reposicionService.registrar(falla(p.idPedido(), 2));
        assertThat(r.estado()).isEqualTo(EstadoReposicion.PENDIENTE);
        assertThat(r.costoEstimado()).isEqualByComparingTo("45");
        assertThat(produccionService.avance(p.idPedido()).reposicionesAbiertas()).isEqualTo(1);

        var terminado = iniciar(p.idPedido(), EtapaProduccion.TERMINADO);
        assertThatThrownBy(() -> produccionService.completarEtapa(terminado.idSeguimiento(), null))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("reposicion");

        reposicionService.cambiarEstado(r.idReposicion(), EstadoReposicion.EN_PROCESO);
        reposicionService.cambiarEstado(r.idReposicion(), EstadoReposicion.REHECHO);
        reposicionService.cambiarEstado(r.idReposicion(), EstadoReposicion.APROBADO);

        assertThat(produccionService.completarEtapa(terminado.idSeguimiento(), null).estadoPedido())
                .isEqualTo(EstadoPedido.LISTO_PARA_DESPACHO);
    }

    @Test
    void reposicion_validaProductoCantidadEstadoYTransiciones() {
        var p = pedidoListoParaCortar(3);
        assertThatThrownBy(() -> reposicionService.registrar(falla(p.idPedido(), 1)))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("en produccion"); // aun no empezo

        iniciar(p.idPedido(), EtapaProduccion.CORTE);
        assertThatThrownBy(() -> reposicionService.registrar(falla(p.idPedido(), 4)))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("solo tiene 3");
        assertThatThrownBy(() -> reposicionService.registrar(new ReposicionRequest(p.idPedido(), idProducto("Buzo Premium"),
                produccion(), "Producción", "Corte", 1, "x", null, null)))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("no incluye");

        var r = reposicionService.registrar(falla(p.idPedido(), 3));
        assertThatThrownBy(() -> reposicionService.cambiarEstado(r.idReposicion(), EstadoReposicion.APROBADO))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("'Pendiente' no puede pasar a 'Aprobado'");
        assertThat(reposicionService.listarAbiertas()).extracting(ReposicionResponse::idReposicion).contains(r.idReposicion());
        assertThat(reposicionService.listarPorPedido(p.idPedido())).hasSize(1);
    }

    @Test
    void flujoCompletoDelNegocio_dePedidoAListoParaDespacho() {
        // 1. Asesor registra el pedido
        var p = pedidoNuevo(20);
        assertThat(p.estadoPedido()).isEqualTo(EstadoPedido.REGISTRADO);
        // 2. Diseño con un rechazo del cliente
        var d = disenoService.asignar(new AsignarDisenoRequest(p.idPedido(), idEmpleadoPorEmail(DISENO)));
        disenoService.iniciarTrabajo(d.idDiseno());
        disenoService.subirMuestra(d.idDiseno(), "https://x/v1.png");
        disenoService.rechazar(d.idDiseno(), "otro azul");
        disenoService.iniciarTrabajo(d.idDiseno());
        disenoService.subirMuestra(d.idDiseno(), "https://x/v2.png");
        assertThat(disenoService.aprobar(d.idDiseno()).estadoPedido()).isEqualTo(EstadoPedido.DISENO_APROBADO);
        // 3. Lista de nombres/tallas y anticipo por QR verificado
        pedidoService.cambiarEstado(p.idPedido(), EstadoPedido.COORDINANDO_LISTA);
        listaConfirmada(p.idPedido());
        var qr = pagoService.registrar(new PagoRequest(p.idPedido(), new BigDecimal("1300"), "QR", null, "QR-FLUJO", null));
        pagoService.verificar(qr.idPago(), idUsuarioPorEmail(ADMIN));
        // 4. Produccion
        for (EtapaProduccion e : EtapaProduccion.values()) {
            hacer(p.idPedido(), e);
        }
        var fin = pedidoService.buscarPorId(p.idPedido());
        assertThat(fin.estadoPedido()).isEqualTo(EstadoPedido.LISTO_PARA_DESPACHO);
        assertThat(fin.estadoPago()).isEqualTo(EstadoPago.ANTICIPO_50);
        assertThat(fin.saldoPendiente()).isEqualByComparingTo("1300");
        assertThat(fin.fechaEntregaEstimada()).isAfter(LocalDate.now());
    }
}
