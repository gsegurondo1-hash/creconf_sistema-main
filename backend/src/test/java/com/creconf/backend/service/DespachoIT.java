package com.creconf.backend.service;

import com.creconf.backend.IntegracionBase;
import com.creconf.backend.RelojDePrueba;
import com.creconf.backend.config.TiempoConfig;
import com.creconf.backend.dto.DespachoResponse;
import com.creconf.backend.dto.Despachos;
import com.creconf.backend.dto.ProgramarDespachoRequest;
import com.creconf.backend.entity.EstadoDespacho;
import com.creconf.backend.entity.TipoEntrega;
import com.creconf.backend.exception.ReglaDeNegocioException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZonedDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Fase 3.8 (V26): delivery propio, envios nacionales con guia, vistas de seguimiento y constancia de entrega. */
class DespachoIT extends IntegracionBase {

    @Autowired DespachoService despachos;
    @Autowired RelojDePrueba reloj;

    @AfterEach
    void relojNormal() {
        reloj.restablecer();
    }

    private Integer almacen() {
        return idUsuarioPorEmail(ALMACEN);
    }

    /** Mañana a las 10:00 en Bolivia (siempre futuro). */
    private OffsetDateTime manana() {
        LocalDate dia = LocalDate.now(reloj).plusDays(1);
        return ZonedDateTime.of(dia, LocalTime.of(10, 0), TiempoConfig.ZONA_BOLIVIA).toOffsetDateTime();
    }

    private DespachoResponse programar(Integer idPedido, TipoEntrega tipo, String empresa) {
        return despachos.programar(new ProgramarDespachoRequest(idPedido, almacen(), tipo, empresa,
                tipo == TipoEntrega.ENVIO_NACIONAL ? "La Paz" : "Santa Cruz de la Sierra",
                tipo == TipoEntrega.RETIRO_ALMACEN ? null : "Av. Banzer 4to anillo", manana()));
    }

    private static boolean contiene(java.util.List<DespachoResponse> l, DespachoResponse d) {
        return l.stream().anyMatch(x -> x.idAgenda().equals(d.idAgenda()));
    }

    @Test
    void delivery_saleConRepartidor_calculaTiempoEnRuta_yEntregaConConstancia() {
        var p = pedidoListoParaDespacho(10);
        var d = programar(p.idPedido(), TipoEntrega.DELIVERY_LOCAL, null);
        assertThat(contiene(despachos.seguimiento(Despachos.Vista.EN_ESPERA, null), d)).isTrue();

        assertThatThrownBy(() -> despachos.marcarEnTransito(new Despachos.Salir(d.idAgenda(), " ", null)))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("repartidor");
        var enRuta = despachos.marcarEnTransito(new Despachos.Salir(d.idAgenda(), "Juan Pérez (moto)", null));
        assertThat(enRuta.estadoDespacho()).isEqualTo(EstadoDespacho.EN_TRANSITO);
        assertThat(enRuta.fechaSalida()).isNotNull();
        assertThat(enRuta.repartidor()).isEqualTo("Juan Pérez (moto)");
        assertThat(contiene(despachos.seguimiento(Despachos.Vista.EN_RUTA, "juan"), d)).isTrue();
        assertThat(contiene(despachos.seguimiento(Despachos.Vista.EN_ESPERA, null), d)).isFalse();
        assertThat(despachos.repartidores()).contains("Juan Pérez (moto)");

        reloj.adelantar(Duration.ofMinutes(45));
        assertThat(despachos.buscarPorPedido(p.idPedido()).minutosEnRuta()).isEqualTo(45);

        pagarSaldo(p.idPedido());
        assertThatThrownBy(() -> despachos.confirmarEntrega(new Despachos.Entregar(d.idAgenda(), null, null, null), almacen()))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("quién recibe");
        var e = despachos.confirmarEntrega(new Despachos.Entregar(d.idAgenda(), "Delegado del club", "7788991", "Todo completo"), almacen());
        assertThat(e.estadoDespacho()).isEqualTo(EstadoDespacho.ENTREGADO);
        assertThat(e.nroConstancia()).matches("CE-\\d{4}-\\d{4}");
        assertThat(e.recibidoPor()).isEqualTo("Delegado del club");
        assertThat(e.documentoRecibe()).isEqualTo("7788991");
        assertThat(e.entregadoPor()).isEqualTo("Almacén");
        assertThat(e.minutosEnRuta()).isEqualTo(45);

        reloj.adelantar(Duration.ofHours(3)); // ya entregado: el tiempo en ruta no sigue corriendo
        assertThat(despachos.buscarPorPedido(p.idPedido()).minutosEnRuta()).isEqualTo(45);
        assertThat(contiene(despachos.seguimiento(Despachos.Vista.ENTREGADOS, null), d)).isTrue();

        byte[] pdf = despachos.constanciaPdf(d.idAgenda());
        assertThat(new String(pdf, 0, 5, StandardCharsets.ISO_8859_1)).isEqualTo("%PDF-");
    }

    @Test
    void conDespacho_enUnaConsulta_soloLosQueYaTienenDespacho() {
        var programado = pedidoListoParaDespacho(2);
        programar(programado.idPedido(), TipoEntrega.RETIRO_ALMACEN, null);
        var sinProgramar = pedidoListoParaDespacho(2);
        assertThat(despachos.conDespacho(java.util.List.of(programado.idPedido(), sinProgramar.idPedido())))
                .containsExactly(programado.idPedido());
        assertThat(despachos.conDespacho(java.util.List.of())).isEmpty();
    }

    @Test
    void envioNacional_exigeGuia_yPuedeEntregarseSinNombreDeQuienRecibe() {
        var p = pedidoListoParaDespacho(3);
        var d = programar(p.idPedido(), TipoEntrega.ENVIO_NACIONAL, "Trans Copacabana");
        assertThat(contiene(despachos.seguimiento(Despachos.Vista.ENVIOS_NACIONALES, null), d)).isTrue();
        assertThatThrownBy(() -> despachos.marcarEnTransito(new Despachos.Salir(d.idAgenda(), null, null)))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("número de guía");
        var s = despachos.marcarEnTransito(new Despachos.Salir(d.idAgenda(), null, "TC-558812"));
        assertThat(s.nroGuia()).isEqualTo("TC-558812");
        assertThat(contiene(despachos.seguimiento(Despachos.Vista.ENVIOS_NACIONALES, "558812"), d)).isTrue();
        assertThat(contiene(despachos.seguimiento(Despachos.Vista.EN_RUTA, null), d)).isFalse(); // en ruta = delivery propio

        pagarSaldo(p.idPedido());
        var e = despachos.confirmarEntrega(new Despachos.Entregar(d.idAgenda(), null, null, "Confirmó por WhatsApp"), almacen());
        assertThat(e.estadoDespacho()).isEqualTo(EstadoDespacho.ENTREGADO);
        assertThat(e.recibidoPor()).isNull();
    }

    @Test
    void retiroEnOficina_quedaSinRecoger_yLaConstanciaSoloTrasEntregar() {
        var p = pedidoListoParaDespacho(2);
        var d = programar(p.idPedido(), TipoEntrega.RETIRO_ALMACEN, null);
        assertThat(contiene(despachos.seguimiento(Despachos.Vista.SIN_RECOGER, null), d)).isTrue();
        assertThat(contiene(despachos.seguimiento(Despachos.Vista.EN_ESPERA, null), d)).isFalse();
        assertThatThrownBy(() -> despachos.constanciaPdf(d.idAgenda()))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("ya se entregó");

        pagarSaldo(p.idPedido());
        var e = despachos.confirmarEntrega(new Despachos.Entregar(d.idAgenda(), "Carlos Medina", "5544332 SC", null), almacen());
        assertThat(e.minutosEnRuta()).isNull(); // un retiro no viaja
        assertThat(contiene(despachos.seguimiento(Despachos.Vista.SIN_RECOGER, null), d)).isFalse();
        assertThat(despachos.constanciaPdf(d.idAgenda())).isNotEmpty();

        // la numeracion de constancias es correlativa
        var p2 = pedidoListoParaDespacho(1);
        var d2 = programar(p2.idPedido(), TipoEntrega.RETIRO_ALMACEN, null);
        pagarSaldo(p2.idPedido());
        var e2 = despachos.confirmarEntrega(new Despachos.Entregar(d2.idAgenda(), "Carlos Medina", null, null), almacen());
        int n = Integer.parseInt(e.nroConstancia().substring(8));
        assertThat(e2.nroConstancia()).endsWith(String.format("%04d", n + 1));
    }

    @Test
    void conRetraso_conteo_yObservadoNoSeEntregaSinReprogramar() {
        Despachos.Conteo antes = despachos.conteo();
        var listo = pedidoListoParaDespacho(1); // sin programar
        assertThat(despachos.conteo().porProgramar()).isEqualTo(antes.porProgramar() + 1);

        var p = pedidoListoParaDespacho(1);
        var d = programar(p.idPedido(), TipoEntrega.DELIVERY_LOCAL, null);
        assertThat(despachos.buscarPorPedido(p.idPedido()).conRetraso()).isFalse();
        assertThat(despachos.conteo().de(Despachos.Vista.EN_ESPERA)).isEqualTo(antes.de(Despachos.Vista.EN_ESPERA) + 1);

        reloj.adelantar(Duration.ofDays(3)); // paso el dia programado y no salio
        var tarde = despachos.buscarPorPedido(p.idPedido());
        assertThat(tarde.conRetraso()).isTrue();
        assertThat(tarde.diasDeRetraso()).isGreaterThanOrEqualTo(2);
        assertThat(contiene(despachos.seguimiento(Despachos.Vista.CON_RETRASO, null), d)).isTrue();

        despachos.marcarEnTransito(new Despachos.Salir(d.idAgenda(), "Juan", null));
        despachos.marcarObservado(d.idAgenda(), "No había nadie");
        pagarSaldo(p.idPedido());
        assertThatThrownBy(() -> despachos.confirmarEntrega(new Despachos.Entregar(d.idAgenda(), "X", null, null), almacen()))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("reprográmalo");
        assertThatThrownBy(() -> despachos.marcarEnTransito(new Despachos.Salir(d.idAgenda(), "Juan", null)))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("reprográmalo");
        assertThat(listo.idPedido()).isNotNull();
    }
}
