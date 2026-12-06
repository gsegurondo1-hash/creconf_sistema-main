package com.creconf.backend.service;

import com.creconf.backend.IntegracionBase;
import com.creconf.backend.dto.AsignarDisenoRequest;
import com.creconf.backend.dto.DisenoResponse;
import com.creconf.backend.entity.EstadoDiseno;
import com.creconf.backend.entity.EstadoPedido;
import com.creconf.backend.exception.ReglaDeNegocioException;
import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.*;

class DisenoServiceIT extends IntegracionBase {

    private Integer diseno() { return idEmpleadoPorEmail(DISENO); }
    /** Segundo diseñador, creado dentro de la prueba (solo hay una cuenta de Diseño). */
    private Integer otroDisenador() {
        return otroEmpleado("Diseñador", "Diseño", "Diseñador de Prueba", "disenador.prueba@creconf.com");
    }

    @Test
    void asignar_creaDisenoNumeradoYPasaElPedidoACoordinandoDiseno() {
        var p = pedidoNuevo(5);
        assertThat(disenoService.delPedido(p.idPedido())).isEmpty(); // aun sin diseñador: vacio, no error
        var d = disenoService.asignar(new AsignarDisenoRequest(p.idPedido(), diseno()));
        assertThat(disenoService.delPedido(p.idPedido())).map(DisenoResponse::idDiseno).contains(d.idDiseno());

        assertThat(d.nroDiseno()).startsWith("DIS-" + LocalDate.now().getYear() + "-");
        assertThat(d.estadoDiseno()).isEqualTo(EstadoDiseno.PENDIENTE);
        assertThat(d.nombreDisenador()).isEqualTo("Diseño");
        assertThat(d.revisiones()).isZero();
        assertThat(d.fechaAsignacion()).isNotNull();
        assertThat(d.estadoPedido()).isEqualTo(EstadoPedido.COORDINANDO_DISENO);
    }

    @Test
    void asignarOtraVez_cambiaDeDisenadorSinCrearOtroDiseno() {
        var p = pedidoNuevo(1);
        Integer otro = otroDisenador();
        var d1 = disenoService.asignar(new AsignarDisenoRequest(p.idPedido(), diseno()));
        var d2 = disenoService.asignar(new AsignarDisenoRequest(p.idPedido(), otro));
        assertThat(d2.idDiseno()).isEqualTo(d1.idDiseno());
        assertThat(d2.nombreDisenador()).isEqualTo("Diseñador de Prueba");
        assertThat(disenoService.bandejaDelDisenador(diseno())).extracting(x -> x.idDiseno()).doesNotContain(d1.idDiseno());
        assertThat(disenoService.bandejaDelDisenador(otro)).extracting(x -> x.idDiseno()).contains(d1.idDiseno());
    }

    @Test
    void soloEmpleadosDeDisenoPuedenSerDisenadores() {
        var p = pedidoNuevo(1);
        assertThatThrownBy(() -> disenoService.asignar(new AsignarDisenoRequest(p.idPedido(), idEmpleadoPorEmail(PRODUCCION))))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("Producción").hasMessageContaining("diseñador");
    }

    @Test
    void rechazoDelCliente_noCancelaElPedido_sumaRevisionYGuardaLoQuePidio() {
        var p = pedidoNuevo(3);
        var d = disenoService.asignar(new AsignarDisenoRequest(p.idPedido(), diseno()));
        var enProceso = disenoService.iniciarTrabajo(d.idDiseno());
        assertThat(enProceso.fechaTrabajo()).isNotNull(); // la pone la BD

        disenoService.subirMuestra(d.idDiseno(), "https://drive.example/v1.png");
        var r = disenoService.rechazar(d.idDiseno(), "  el escudo mas grande  ");
        assertThat(r.estadoDiseno()).isEqualTo(EstadoDiseno.RECHAZADO);
        assertThat(r.revisiones()).isEqualTo(1);
        assertThat(r.observacionesCliente()).isEqualTo("el escudo mas grande");
        assertThat(r.estadoPedido()).isEqualTo(EstadoPedido.COORDINANDO_DISENO); // antes de V8: Cancelado

        // segunda vuelta
        disenoService.iniciarTrabajo(d.idDiseno());
        disenoService.subirMuestra(d.idDiseno(), "https://drive.example/v2.png");
        var aprobado = disenoService.aprobar(d.idDiseno());
        assertThat(aprobado.estadoDiseno()).isEqualTo(EstadoDiseno.APROBADO);
        assertThat(aprobado.revisiones()).isEqualTo(1);
        assertThat(aprobado.fechaAprobacion()).isNotNull();
        assertThat(aprobado.tiempoRespuestaHoras()).isNotNull();
        assertThat(aprobado.archivoMuestraUrl()).endsWith("v2.png");
    }

    @Test
    void aprobar_llevaElPedidoADisenoAprobado_noAProduccion() {
        var p = pedidoNuevo(2);
        var d = disenoAprobado(p.idPedido());
        assertThat(d.estadoPedido()).isEqualTo(EstadoPedido.DISENO_APROBADO); // antes de V8: En Producción
        assertThat(pedidoService.buscarPorId(p.idPedido()).estadoPedido()).isEqualTo(EstadoPedido.DISENO_APROBADO);
    }

    @Test
    void aprobarSinMuestra_ySinHaberEmpezado_seRechaza() {
        var p = pedidoNuevo(1);
        var d = disenoService.asignar(new AsignarDisenoRequest(p.idPedido(), diseno()));
        assertThatThrownBy(() -> disenoService.aprobar(d.idDiseno()))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("en proceso");
        disenoService.iniciarTrabajo(d.idDiseno());
        assertThatThrownBy(() -> disenoService.aprobar(d.idDiseno()))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("no tiene muestra");
    }

    @Test
    void disenoAprobado_yaNoSeToca() {
        var p = pedidoNuevo(1);
        var d = disenoAprobado(p.idPedido());
        assertThatThrownBy(() -> disenoService.rechazar(d.idDiseno(), "otro cambio"))
                .isInstanceOf(ReglaDeNegocioException.class);
        assertThatThrownBy(() -> disenoService.subirMuestra(d.idDiseno(), "https://x/otra.png"))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("ya esta aprobado");
        Integer otro = otroDisenador();
        assertThatThrownBy(() -> disenoService.asignar(new AsignarDisenoRequest(p.idPedido(), otro)))
                .isInstanceOf(ReglaDeNegocioException.class);
    }

    @Test
    void pedidoCancelado_congelaSuDiseno() {
        var p = pedidoNuevo(1);
        var d = disenoService.asignar(new AsignarDisenoRequest(p.idPedido(), diseno()));
        pedidoService.cambiarEstado(p.idPedido(), EstadoPedido.CANCELADO);
        assertThatThrownBy(() -> disenoService.iniciarTrabajo(d.idDiseno()))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("Cancelado");
    }

    @Test
    void rechazarExigeDecirQuePidioElCliente() {
        var p = pedidoNuevo(1);
        var d = disenoService.asignar(new AsignarDisenoRequest(p.idPedido(), diseno()));
        disenoService.iniciarTrabajo(d.idDiseno());
        assertThatThrownBy(() -> disenoService.rechazar(d.idDiseno(), " "))
                .isInstanceOf(ConstraintViolationException.class);
    }
}
