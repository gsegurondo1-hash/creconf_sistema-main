package com.creconf.backend.service;

import com.creconf.backend.IntegracionBase;
import com.creconf.backend.dto.Archivos;
import com.creconf.backend.dto.AsignarDisenoRequest;
import com.creconf.backend.dto.DisenoResponse;
import com.creconf.backend.entity.EstadoDiseno;
import com.creconf.backend.entity.EstadoPedido;
import com.creconf.backend.exception.RecursoNoEncontradoException;
import com.creconf.backend.exception.ReglaDeNegocioException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Fase 3.4 (V21): pautas del asesor, muestras como imagen con versiones, aviso al asesor y control mensual. */
class DisenoPautasYMuestrasIT extends IntegracionBase {

    @Autowired NotificacionService notificacionService;

    private static Archivos.Subido png(String nombre) {
        return new Archivos.Subido(nombre, "image/png", PagosYFacturaIT.PNG);
    }

    private DisenoResponse disenoAsignado() {
        var p = pedidoNuevo(4);
        return disenoService.asignar(new AsignarDisenoRequest(p.idPedido(), idEmpleadoPorEmail(DISENO)));
    }

    @Test
    void pautas_textoEImagenesDeReferencia() {
        var d = disenoAsignado();
        Integer asesor = idUsuarioPorEmail(VENTAS);

        var conTexto = disenoService.guardarPautas(d.idDiseno(), "  Escudo al pecho, azul marino  ");
        assertThat(conTexto.pautasTexto()).isEqualTo("Escudo al pecho, azul marino");

        var ref1 = disenoService.agregarPautaImagen(d.idDiseno(), png("escudo.png"), asesor);
        disenoService.agregarPautaImagen(d.idDiseno(), png("colores.png"), asesor);
        assertThat(disenoService.pautasImagen(d.idDiseno())).extracting(x -> x.nombre())
                .containsExactly("escudo.png", "colores.png");
        assertThat(ref1.subidaPor()).isEqualTo("Ventas");
        assertThat(disenoService.buscarPorId(d.idDiseno()).imagenesPauta()).isEqualTo(2);
        assertThat(disenoService.imagen(d.idDiseno(), ref1.idArchivo()).tipoMime()).isEqualTo("image/png");

        disenoService.quitarPautaImagen(ref1.idPautaImagen());
        assertThat(disenoService.pautasImagen(d.idDiseno())).hasSize(1);
    }

    @Test
    void muestraImagen_creaVersiones_pasaAEnProceso_yAvisaAlAsesor() {
        var d = disenoAsignado();
        Integer asesor = idUsuarioPorEmail(VENTAS);
        Integer disenador = idUsuarioPorEmail(DISENO);
        long antes = notificacionService.sinLeer(asesor);

        var v1 = disenoService.subirMuestraImagen(d.idDiseno(), png("v1.png"), "primera idea", disenador);
        assertThat(v1.estadoDiseno()).isEqualTo(EstadoDiseno.EN_PROCESO); // ya esta trabajando
        assertThat(v1.fechaTrabajo()).isNotNull();
        assertThat(v1.versionMuestra()).isEqualTo(1);
        assertThat(v1.tieneMuestra()).isTrue();

        disenoService.rechazar(d.idDiseno(), "otro tono de azul");
        var v2 = disenoService.subirMuestraImagen(d.idDiseno(), png("v2.png"), null, disenador);
        assertThat(v2.estadoDiseno()).isEqualTo(EstadoDiseno.EN_PROCESO);
        assertThat(v2.versionMuestra()).isEqualTo(2);
        assertThat(disenoService.muestras(d.idDiseno())).extracting(m -> m.version()).containsExactly(2, 1);
        assertThat(disenoService.muestras(d.idDiseno()).get(1).comentario()).isEqualTo("primera idea");
        assertThat(v2.idArchivoMuestra()).isEqualTo(disenoService.muestras(d.idDiseno()).get(0).idArchivo());

        // el asesor recibio un aviso por cada muestra, con enlace al pedido
        assertThat(notificacionService.sinLeer(asesor)).isEqualTo(antes + 2);
        var aviso = notificacionService.recientes(asesor, 5).get(0);
        assertThat(aviso.tipo()).isEqualTo(NotificacionService.MUESTRA_DISENO);
        assertThat(aviso.ruta()).isEqualTo("pedidos/" + d.idPedido());
        assertThat(aviso.mensaje()).contains("versión 2");

        // solo el dueño marca su aviso como leido
        assertThatThrownBy(() -> notificacionService.marcarLeida(aviso.idNotificacion(), disenador))
                .isInstanceOf(RecursoNoEncontradoException.class);
        notificacionService.marcarLeida(aviso.idNotificacion(), asesor);
        assertThat(notificacionService.sinLeer(asesor)).isEqualTo(antes + 1);
        notificacionService.marcarTodasLeidas(asesor);
        assertThat(notificacionService.sinLeer(asesor)).isZero();

        // con la muestra en imagen se puede aprobar
        var aprobado = disenoService.aprobar(d.idDiseno());
        assertThat(aprobado.estadoPedido()).isEqualTo(EstadoPedido.DISENO_APROBADO);
        assertThatThrownBy(() -> disenoService.subirMuestraImagen(d.idDiseno(), png("v3.png"), null, disenador))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("aprobado");
        assertThatThrownBy(() -> disenoService.guardarPautas(d.idDiseno(), "cambio tarde"))
                .isInstanceOf(ReglaDeNegocioException.class);
    }

    @Test
    void siElAsesorCargaLaMuestra_noSeAvisaASiMismo() {
        var d = disenoAsignado();
        Integer asesor = idUsuarioPorEmail(VENTAS);
        long antes = notificacionService.sinLeer(asesor);
        disenoService.subirMuestraImagen(d.idDiseno(), png("v1.png"), null, asesor);
        assertThat(notificacionService.sinLeer(asesor)).isEqualTo(antes);
    }

    @Test
    void imagen_soloSiEsDeEseDiseno() {
        var a = disenoAsignado();
        var b = disenoAsignado();
        var ref = disenoService.agregarPautaImagen(a.idDiseno(), png("ref.png"), idUsuarioPorEmail(VENTAS));
        assertThatThrownBy(() -> disenoService.imagen(b.idDiseno(), ref.idArchivo()))
                .isInstanceOf(RecursoNoEncontradoException.class);
    }

    @Test
    void sinMuestra_noSePuedeAprobar() {
        var d = disenoAsignado();
        assertThatThrownBy(() -> disenoService.aprobar(d.idDiseno())).isInstanceOf(ReglaDeNegocioException.class);
    }

    @Test
    void resumenMensual_cuentaAsignadosAprobadosYRevisiones() {
        int anio = LocalDate.now(ZoneId.of("America/La_Paz")).getYear();
        int mes = LocalDate.now(ZoneId.of("America/La_Paz")).getMonthValue();
        var antes = disenoService.resumenMensual(anio).stream()
                .filter(r -> r.mes() == mes && r.disenador().equals("Diseño")).findFirst();

        var d = disenoAsignado();
        Integer disenador = idUsuarioPorEmail(DISENO);
        disenoService.subirMuestraImagen(d.idDiseno(), png("v1.png"), null, disenador);
        disenoService.rechazar(d.idDiseno(), "cambiar");
        disenoService.subirMuestraImagen(d.idDiseno(), png("v2.png"), null, disenador);
        disenoService.aprobar(d.idDiseno());
        disenoAsignado(); // otro sin aprobar

        var fila = disenoService.resumenMensual(anio).stream()
                .filter(r -> r.mes() == mes && r.disenador().equals("Diseño")).findFirst().orElseThrow();
        assertThat(fila.asignados()).isEqualTo(antes.map(r -> r.asignados()).orElse(0L) + 2);
        assertThat(fila.aprobados()).isEqualTo(antes.map(r -> r.aprobados()).orElse(0L) + 1);
        assertThat(fila.revisiones()).isEqualTo(antes.map(r -> r.revisiones()).orElse(0L) + 1);
        assertThat(fila.promedioHoras()).isNotNull();
    }
}
