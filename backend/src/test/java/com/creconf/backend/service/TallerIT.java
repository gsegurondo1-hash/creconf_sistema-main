package com.creconf.backend.service;

import com.creconf.backend.IntegracionBase;
import com.creconf.backend.RelojDePrueba;
import com.creconf.backend.dto.IniciarEtapaRequest;
import com.creconf.backend.dto.Taller;
import com.creconf.backend.entity.EstadoPedido;
import com.creconf.backend.entity.EtapaProduccion;
import com.creconf.backend.exception.DuplicadoException;
import com.creconf.backend.exception.ReglaDeNegocioException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Fase 3.6 (V24): flujo de areas editable, entrada/salida por control de calidad, metas, recorrido y bajada a ATC. */
class TallerIT extends IntegracionBase {

    @Autowired TallerService taller;
    @Autowired NotificacionService notificacionService;
    @Autowired RelojDePrueba reloj;

    @AfterEach
    void relojNormal() {
        reloj.restablecer();
    }

    private Integer qc() {
        return idUsuarioPorEmail(PRODUCCION);
    }

    private Integer areaId(String nombre) {
        return taller.areas(true).stream().filter(a -> a.nombre().equals(nombre)).findFirst().orElseThrow().idArea();
    }

    /** Recorre todas las areas del pedido (entrar/salir) y deja el pedido listo para bajar a ATC. */
    private void recorrerTodo(Integer idPedido) {
        taller.entrar(idPedido, qc());
        int n = taller.recorrido(idPedido).size();
        for (int i = 1; i < n; i++) {
            taller.pasarASiguiente(idPedido, null, qc());
        }
        taller.salir(idPedido, null, qc());
    }

    @Test
    void flujoInicial_sonLasCincoAreasDeAntes() {
        assertThat(taller.areas(false)).extracting(Taller.Area::nombre)
                .containsExactly("Corte", "Impresión", "Confección", "Plancha", "Terminado");
    }

    @Test
    void primeraEntrada_iniciaProduccion_copiaElFlujo_yRegistraHoraYQuien() {
        var p = pedidoListoParaCortar(4);
        var paso = taller.entrar(p.idPedido(), qc());
        assertThat(paso.area()).isEqualTo("Corte");
        assertThat(paso.entrada()).isNotNull();
        assertThat(paso.registroEntrada()).isEqualTo("Producción");
        assertThat(pedidoService.buscarPorId(p.idPedido()).estadoPedido()).isEqualTo(EstadoPedido.EN_PRODUCCION);
        assertThat(taller.recorrido(p.idPedido())).hasSize(5);
        assertThat(taller.usaFlujoDeAreas(p.idPedido())).isTrue();

        // el pedido conserva su flujo aunque el Administrador agregue un area despues
        taller.agregarArea("Bordado", null);
        assertThat(taller.recorrido(p.idPedido())).hasSize(5);
        // y ya no se puede usar el flujo anterior de 5 etapas con este pedido
        assertThatThrownBy(() -> produccionService.iniciarEtapa(new IniciarEtapaRequest(p.idPedido(), EtapaProduccion.IMPRESION,
                idEmpleadoPorEmail(PRODUCCION), null)))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("flujo de áreas");
    }

    @Test
    void conFlujoAnterior_enUnaConsulta_daLoMismoQuePreguntarPedidoPorPedido() {
        var porAreas = pedidoListoParaCortar(2);
        taller.entrar(porAreas.idPedido(), qc());
        var anterior = pedidoListoParaCortar(2);
        produccionService.iniciarEtapa(new IniciarEtapaRequest(anterior.idPedido(), EtapaProduccion.CORTE,
                idEmpleadoPorEmail(PRODUCCION), null));
        var sinEmpezar = pedidoNuevo(1);

        var ids = java.util.List.of(porAreas.idPedido(), anterior.idPedido(), sinEmpezar.idPedido());
        assertThat(taller.conFlujoAnterior(ids)).containsExactly(anterior.idPedido());
        for (Integer id : ids) {
            assertThat(taller.conFlujoAnterior(java.util.List.of(id)).contains(id)).isEqualTo(!taller.usaFlujoDeAreas(id));
        }
        assertThat(taller.conFlujoAnterior(java.util.List.of())).isEmpty();
    }

    @Test
    void entrarAlTaller_exigeListaY50PorCiento() {
        var sinNada = pedidoNuevo(2);
        assertThatThrownBy(() -> taller.entrar(sinNada.idPedido(), qc()))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("Coordinando Lista");
        disenoAprobado(sinNada.idPedido());
        pedidoService.cambiarEstado(sinNada.idPedido(), EstadoPedido.COORDINANDO_LISTA);
        assertThatThrownBy(() -> taller.entrar(sinNada.idPedido(), qc()))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("lista confirmada");
        listaConfirmada(sinNada.idPedido());
        assertThatThrownBy(() -> taller.entrar(sinNada.idPedido(), qc()))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("50%");
        assertThat(taller.tablero().porIniciar()).anySatisfy(x -> {
            assertThat(x.idPedido()).isEqualTo(sinNada.idPedido());
            assertThat(x.nota()).contains("Falta el 50%");
        });
    }

    @Test
    void entradaYSalidaEnOrden_conHorasYDemoraContraLaMeta() {
        taller.editarArea(areaId("Corte"), "Corte", new BigDecimal("2"));
        var p = pedidoListoParaCortar(4);
        taller.entrar(p.idPedido(), qc());
        assertThatThrownBy(() -> taller.entrar(p.idPedido(), qc()))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("registra primero su salida");

        reloj.adelantar(Duration.ofHours(3)); // la meta de Corte es 2 h
        var tablero = taller.tablero();
        var enCorte = tablero.areas().stream().filter(c -> c.area().equals("Corte")).findFirst().orElseThrow().adentro();
        assertThat(enCorte).anySatisfy(x -> {
            assertThat(x.idPedido()).isEqualTo(p.idPedido());
            assertThat(x.demorado()).isTrue();
            assertThat(x.horas()).isEqualByComparingTo("3.00");
        });

        var salida = taller.salir(p.idPedido(), "Se cortó con la tela nueva", qc());
        assertThat(salida.horas()).isEqualByComparingTo("3.00");
        assertThat(salida.demorado()).isTrue();
        assertThat(salida.observacion()).isEqualTo("Se cortó con la tela nueva");
        assertThatThrownBy(() -> taller.salir(p.idPedido(), null, qc()))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("registra primero su entrada");
        // fuera de Corte y esperando entrar a Impresion
        assertThat(taller.tablero().areas().stream().filter(c -> c.area().equals("Impresión")).findFirst().orElseThrow()
                .porEntrar()).extracting(Taller.PedidoTaller::idPedido).contains(p.idPedido());

        var impresion = taller.entrar(p.idPedido(), qc());
        assertThat(impresion.area()).isEqualTo("Impresión");

        // metricas del dia: Corte con un paso de 3 h, demorado
        LocalDate hoy = LocalDate.now(reloj.withZone(ZoneId.of("America/La_Paz")));
        var corte = taller.metricas(hoy, hoy).stream().filter(m -> m.area().equals("Corte")).findFirst().orElseThrow();
        assertThat(corte.pasos()).isGreaterThanOrEqualTo(1);
        assertThat(corte.demorados()).isGreaterThanOrEqualTo(1);
    }

    @Test
    void bajadaAtc_incompletaNoBaja_completaPasaAListoParaDespacho_yAvisaAlAsesor() {
        var p = pedidoListoParaCortar(4);
        assertThatThrownBy(() -> taller.bajarAAtc(new Taller.Bajar(p.idPedido(), true, 4, null, idEmpleadoPorEmail(VENTAS)), qc()))
                .isInstanceOf(ReglaDeNegocioException.class); // aun no esta en el taller
        recorrerTodo(p.idPedido());
        assertThat(taller.tablero().listosParaAtc()).extracting(Taller.PedidoTaller::idPedido).contains(p.idPedido());

        // incompleto: no se baja y queda la observacion
        assertThatThrownBy(() -> taller.bajarAAtc(new Taller.Bajar(p.idPedido(), false, 3, " ", null), qc()))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("Anota qué falta");
        var noBajo = taller.bajarAAtc(new Taller.Bajar(p.idPedido(), false, 3, "Falta 1 polera talla M", null), qc());
        assertThat(noBajo.completo()).isFalse();
        assertThat(pedidoService.buscarPorId(p.idPedido()).estadoPedido()).isEqualTo(EstadoPedido.EN_PRODUCCION);
        assertThat(taller.tablero().listosParaAtc()).anySatisfy(x -> assertThat(x.nota()).contains("Falta 1 polera"));

        // el conteo no cuadra: no se puede marcar completo
        assertThatThrownBy(() -> taller.bajarAAtc(new Taller.Bajar(p.idPedido(), true, 3, null, idEmpleadoPorEmail(VENTAS)), qc()))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("Contaste 3 de 4");
        // quien recibe debe ser de Atencion al Cliente (Ventas)
        assertThatThrownBy(() -> taller.bajarAAtc(new Taller.Bajar(p.idPedido(), true, 4, null, idEmpleadoPorEmail(ALMACEN)), qc()))
                .isInstanceOf(ReglaDeNegocioException.class);

        Integer asesor = idUsuarioPorEmail(VENTAS);
        long avisos = notificacionService.sinLeer(asesor);
        var bajo = taller.bajarAAtc(new Taller.Bajar(p.idPedido(), true, 4, null, idEmpleadoPorEmail(VENTAS)), qc());
        assertThat(bajo.completo()).isTrue();
        assertThat(bajo.entrega()).isEqualTo("Producción");
        assertThat(bajo.recibe()).isEqualTo("Ventas");
        assertThat(pedidoService.buscarPorId(p.idPedido()).estadoPedido()).isEqualTo(EstadoPedido.LISTO_PARA_DESPACHO);
        assertThat(notificacionService.sinLeer(asesor)).isEqualTo(avisos + 1);
        assertThat(taller.bajadas(p.idPedido())).hasSize(2);
        assertThat(taller.bajadasRecientes(10)).extracting(Taller.Bajada::idPedido).contains(p.idPedido());
        assertThatThrownBy(() -> taller.bajarAAtc(new Taller.Bajar(p.idPedido(), true, 4, null, idEmpleadoPorEmail(VENTAS)), qc()))
                .isInstanceOf(ReglaDeNegocioException.class);
    }

    @Test
    void flujo_loEditaElAdministrador_agregarOrdenarOcultarEliminar() {
        var bordado = taller.agregarArea("Bordado", new BigDecimal("5"));
        assertThat(taller.areas(false)).extracting(Taller.Area::nombre).endsWith("Bordado");
        assertThatThrownBy(() -> taller.agregarArea("bordado", null)).isInstanceOf(DuplicadoException.class);
        taller.moverArea(bordado.idArea(), true);
        assertThat(taller.areas(false)).extracting(Taller.Area::nombre).endsWith("Bordado", "Terminado");
        taller.editarArea(bordado.idArea(), "Bordado y parches", new BigDecimal("6.5"));
        assertThat(taller.areas(false).stream().filter(a -> a.idArea().equals(bordado.idArea())).findFirst().orElseThrow().metaHoras())
                .isEqualByComparingTo("6.5");
        assertThatThrownBy(() -> taller.editarArea(bordado.idArea(), "x", new BigDecimal("-1")))
                .isInstanceOf(ReglaDeNegocioException.class);

        // un pedido que empieza ahora incluye el area nueva; ocultarla no cambia su recorrido
        var p = pedidoListoParaCortar(2);
        taller.entrar(p.idPedido(), qc());
        assertThat(taller.recorrido(p.idPedido())).extracting(Taller.Paso::area).contains("Bordado y parches");
        taller.mostrarArea(bordado.idArea(), false);
        assertThat(taller.areas(false)).extracting(Taller.Area::idArea).doesNotContain(bordado.idArea());
        assertThat(taller.recorrido(p.idPedido())).hasSize(6);
        // usada: no se elimina
        assertThatThrownBy(() -> taller.eliminarArea(bordado.idArea()))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("ocúltala");
        var sinUso = taller.agregarArea("Prueba", null);
        taller.eliminarArea(sinUso.idArea());
        assertThat(taller.areas(true)).extracting(Taller.Area::idArea).doesNotContain(sinUso.idArea());
    }

    @Test
    void pedidosConElFlujoAnterior_siguenConSusEtapas() {
        var p = pedidoListoParaCortar(2);
        produccionService.iniciarEtapa(new IniciarEtapaRequest(p.idPedido(), EtapaProduccion.CORTE, idEmpleadoPorEmail(PRODUCCION), null));
        assertThat(taller.usaFlujoDeAreas(p.idPedido())).isFalse();
        assertThat(taller.tablero().flujoAnterior()).isGreaterThanOrEqualTo(1);
        assertThat(List.of(taller.recorrido(p.idPedido()))).allSatisfy(r -> assertThat(r).isEmpty());
    }
}
