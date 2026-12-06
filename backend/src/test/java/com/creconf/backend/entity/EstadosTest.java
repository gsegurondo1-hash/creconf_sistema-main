package com.creconf.backend.entity;

import com.creconf.backend.entity.converter.EstadoConfirmacionPagoConverter;
import com.creconf.backend.entity.converter.EstadoPagoConverter;
import com.creconf.backend.entity.converter.EstadoPedidoConverter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static com.creconf.backend.entity.EstadoPedido.*;
import static org.assertj.core.api.Assertions.*;

/** Pruebas unitarias (sin BD): corren siempre con mvn test. */
class EstadosTest {

    @ParameterizedTest
    @EnumSource(EstadoPedido.class)
    void estadoPedido_idaYVueltaPorElConverter(EstadoPedido e) {
        var c = new EstadoPedidoConverter();
        assertThat(c.convertToEntityAttribute(c.convertToDatabaseColumn(e))).isEqualTo(e);
    }

    @ParameterizedTest
    @EnumSource(EstadoPago.class)
    void estadoPago_idaYVueltaPorElConverter(EstadoPago e) {
        var c = new EstadoPagoConverter();
        assertThat(c.convertToEntityAttribute(c.convertToDatabaseColumn(e))).isEqualTo(e);
    }

    @ParameterizedTest
    @EnumSource(EstadoConfirmacionPago.class)
    void estadoConfirmacion_idaYVueltaPorElConverter(EstadoConfirmacionPago e) {
        var c = new EstadoConfirmacionPagoConverter();
        assertThat(c.convertToEntityAttribute(c.convertToDatabaseColumn(e))).isEqualTo(e);
    }

    @Test
    void valoresDeBdConTildesYEspacios() {
        assertThat(DISENO_APROBADO.getValorBd()).isEqualTo("Diseño Aprobado");
        assertThat(EN_PRODUCCION.getValorBd()).isEqualTo("En Producción");
        assertThat(EstadoPago.ANTICIPO_50.getValorBd()).isEqualTo("Anticipo 50%");
        assertThat(EstadoPedido.desde("Listo para Despacho")).isEqualTo(LISTO_PARA_DESPACHO);
    }

    @Test
    void valorDesconocidoFallaConMensajeClaro() {
        assertThatThrownBy(() -> EstadoPedido.desde("Perdido"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Perdido").hasMessageContaining("EstadoPedido");
    }

    @Test
    void aMano_soloDisenoAprobadoACoordinandoListaYCancelar() {
        assertThat(DISENO_APROBADO.puedePasarManualmenteA(COORDINANDO_LISTA)).isTrue();
        assertThat(REGISTRADO.puedePasarManualmenteA(CANCELADO)).isTrue();
    }

    @Test
    void losPasosDeOtrosModulosNoSeHacenAMano() {
        assertThat(REGISTRADO.puedePasarManualmenteA(COORDINANDO_DISENO)).isFalse();   // asignar diseñador
        assertThat(COORDINANDO_DISENO.puedePasarManualmenteA(DISENO_APROBADO)).isFalse(); // aprobar diseño
        assertThat(COORDINANDO_LISTA.puedePasarManualmenteA(EN_PRODUCCION)).isFalse();  // iniciar Corte
        assertThat(EN_PRODUCCION.puedePasarManualmenteA(LISTO_PARA_DESPACHO)).isFalse();
        assertThat(LISTO_PARA_DESPACHO.puedePasarManualmenteA(ENTREGADO)).isFalse();
        assertThat(REGISTRADO.puedePasarManualmenteA(EN_PRODUCCION)).isFalse();
        for (EstadoPedido e : EstadoPedido.values()) {
            assertThat(e.comoSeLlega()).isNotBlank();
        }
    }

    @Test
    void etapasEnOrden() {
        assertThat(EtapaProduccion.CORTE.anterior()).isNull();
        assertThat(EtapaProduccion.IMPRESION.anterior()).isEqualTo(EtapaProduccion.CORTE);
        assertThat(EtapaProduccion.TERMINADO.anterior()).isEqualTo(EtapaProduccion.PLANCHA);
        assertThat(EtapaProduccion.total()).isEqualTo(5);
        assertThat(EtapaProduccion.CONFECCION.getValorBd()).isEqualTo("Confección");
    }

    @Test
    void transicionesDeReposicion() {
        assertThat(EstadoReposicion.PENDIENTE.puedePasarA(EstadoReposicion.EN_PROCESO)).isTrue();
        assertThat(EstadoReposicion.REHECHO.puedePasarA(EstadoReposicion.EN_PROCESO)).isTrue(); // sigue mal
        assertThat(EstadoReposicion.PENDIENTE.puedePasarA(EstadoReposicion.APROBADO)).isFalse();
        assertThat(EstadoReposicion.APROBADO.puedePasarA(EstadoReposicion.EN_PROCESO)).isFalse();
        assertThat(EstadoReposicion.RECHAZADO.estaAbierta()).isFalse();
    }

    @ParameterizedTest
    @EnumSource(EstadoDiseno.class)
    void estadoDiseno_idaYVuelta(EstadoDiseno e) {
        var c = new com.creconf.backend.entity.converter.EstadoDisenoConverter();
        assertThat(c.convertToEntityAttribute(c.convertToDatabaseColumn(e))).isEqualTo(e);
    }

    @ParameterizedTest
    @EnumSource(EtapaProduccion.class)
    void etapa_idaYVuelta(EtapaProduccion e) {
        var c = new com.creconf.backend.entity.converter.EtapaProduccionConverter();
        assertThat(c.convertToEntityAttribute(c.convertToDatabaseColumn(e))).isEqualTo(e);
    }

    @Test
    void soloSeCancelaAntesDeProduccion() {
        assertThat(REGISTRADO.puedePasarManualmenteA(CANCELADO)).isTrue();
        assertThat(COORDINANDO_LISTA.puedePasarManualmenteA(CANCELADO)).isTrue();
        assertThat(EN_PRODUCCION.puedePasarManualmenteA(CANCELADO)).isFalse();
        assertThat(ENTREGADO.puedePasarManualmenteA(CANCELADO)).isFalse();
    }

    @Test
    void estadosFinales() {
        assertThat(ENTREGADO.esFinal()).isTrue();
        assertThat(CANCELADO.esFinal()).isTrue();
        assertThat(LISTO_PARA_DESPACHO.esFinal()).isFalse();
    }
}
