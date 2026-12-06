package com.creconf.backend.service;

import com.creconf.backend.IntegracionBase;
import com.creconf.backend.dto.Archivos;
import com.creconf.backend.dto.IniciarEtapaRequest;
import com.creconf.backend.dto.Listas;
import com.creconf.backend.dto.PagoRequest;
import com.creconf.backend.entity.EstadoPedido;
import com.creconf.backend.entity.EtapaProduccion;
import com.creconf.backend.entity.MoldeLista;
import com.creconf.backend.exception.DuplicadoException;
import com.creconf.backend.exception.ReglaDeNegocioException;
import com.creconf.backend.seguridad.AreaPorRol;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Fase 3.5 (V22): Coordinador de listas, lista confirmada con versiones, Nº de hoja de trabajo y reporte por tallas. */
class ListasIT extends IntegracionBase {

    @Autowired NotificacionService notificacionService;
    @Autowired EntityManager em;

    private Integer conjunto;
    private Integer soloPolera;
    private Integer coordinador; // id_usuario

    @BeforeEach
    void preparar() {
        conjunto = tipo("Conjunto");
        soloPolera = tipo("Solo polera");
        Integer idEmpleado = otroEmpleado("Coordinador de listas", "Coordinación de listas", "Coordinadora de Prueba",
                "coordinadora.prueba@creconf.com");
        coordinador = jdbc.queryForObject("SELECT id_usuario FROM empleado WHERE id_empleado = ?", Integer.class, idEmpleado);
    }

    private Integer tipo(String nombre) {
        return listaService.tiposDePrenda().stream().filter(t -> t.nombre().equals(nombre)).findFirst().orElseThrow().idTipoPrenda();
    }

    /** Pedido de 21 prendas ya en "Coordinando Lista". */
    private Integer pedidoEnCoordinacion() {
        var p = pedidoNuevo(21);
        disenoAprobado(p.idPedido());
        pedidoService.cambiarEstado(p.idPedido(), EstadoPedido.COORDINANDO_LISTA);
        return p.idPedido();
    }

    /** Ejemplo del documento: M = 8 conjuntos + 2 solo poleras; L = 8 conjuntos + 3 solo poleras (21). */
    private List<Listas.Celda> ejemplo() {
        return List.of(
                new Listas.Celda(MoldeLista.HOMBRE, "M", conjunto, 8),
                new Listas.Celda(MoldeLista.HOMBRE, "M", soloPolera, 2),
                new Listas.Celda(MoldeLista.HOMBRE, "L", conjunto, 8),
                new Listas.Celda(MoldeLista.HOMBRE, "L", soloPolera, 3),
                new Listas.Celda(MoldeLista.NINO, "10", conjunto, 0)); // las celdas en 0 se ignoran
    }

    @Test
    void rolNuevo_tieneSuAreaYPuedeIniciarSesion() {
        assertThat(AreaPorRol.deNombreRolBd("Coordinador de listas")).contains("Coordinación de listas");
        assertThat(AreaPorRol.puedeIniciarSesion("Coordinador de listas")).isTrue();
    }

    @Test
    void coordinadoresRecibenAvisoCuandoUnPedidoPasaACoordinandoLista() {
        long antes = notificacionService.sinLeer(coordinador);
        Integer idPedido = pedidoEnCoordinacion();
        assertThat(notificacionService.sinLeer(coordinador)).isEqualTo(antes + 1);
        assertThat(notificacionService.recientes(coordinador, 1).get(0).ruta()).isEqualTo("listas");
        assertThat(listaService.porCargar()).extracting(Listas.PedidoLista::idPedido).contains(idPedido);
    }

    @Test
    void confirmar_cuadraConElPedido_asignaHojaDeTrabajo_yAvisaAlAsesor() {
        Integer idPedido = pedidoEnCoordinacion();
        Integer asesor = idUsuarioPorEmail(VENTAS);
        long avisosAsesor = notificacionService.sinLeer(asesor);

        var l = listaService.confirmar(new Listas.Confirmar(idPedido, " Dry fit ", "Polera Premium", "Cuello V",
                null, ejemplo(), List.of(new Listas.Observacion(MoldeLista.HOMBRE, "L", "1 con manga larga"))), null, coordinador);

        assertThat(l.version()).isEqualTo(1);
        assertThat(l.totalUnidades()).isEqualTo(21);
        assertThat(l.tela()).isEqualTo("Dry fit");
        assertThat(l.coordinador()).isEqualTo("Coordinadora de Prueba");
        assertThat(l.cantidad(MoldeLista.HOMBRE, "M", conjunto)).isEqualTo(8);
        assertThat(l.cantidad(MoldeLista.HOMBRE, "L", soloPolera)).isEqualTo(3);
        assertThat(l.totalMolde(MoldeLista.HOMBRE)).isEqualTo(21);
        assertThat(l.observacion(MoldeLista.HOMBRE, "L")).isEqualTo("1 con manga larga");
        assertThat(l.nroHojaTrabajo()).matches("HT-\\d{4}-\\d{4}");
        assertThat(notificacionService.sinLeer(asesor)).isEqualTo(avisosAsesor + 1);
        assertThat(listaService.porCargar()).extracting(Listas.PedidoLista::idPedido).doesNotContain(idPedido);
        assertThat(listaService.confirmadas(10)).extracting(Listas.PedidoLista::idPedido).contains(idPedido);

        // la hoja de trabajo es unica: el siguiente pedido recibe el numero siguiente
        Integer otro = pedidoEnCoordinacion();
        var l2 = listaService.confirmar(new Listas.Confirmar(otro, null, null, null, null, ejemplo(), List.of()), null, coordinador);
        int n1 = Integer.parseInt(l.nroHojaTrabajo().substring(8));
        assertThat(l2.nroHojaTrabajo()).isEqualTo(l.nroHojaTrabajo().substring(0, 8) + String.format("%04d", n1 + 1));
    }

    @Test
    void siNoCuadra_diceCuantoFaltaYNoConfirma() {
        Integer idPedido = pedidoEnCoordinacion();
        var corta = List.of(new Listas.Celda(MoldeLista.MUJER, "S", conjunto, 18));
        assertThatThrownBy(() -> listaService.confirmar(new Listas.Confirmar(idPedido, null, null, null, null, corta, List.of()),
                null, coordinador))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("suma 18").hasMessageContaining("Faltan 3");
        assertThat(listaService.vigente(idPedido)).isEmpty();
    }

    @Test
    void tallasDeOtroMolde_oListaVacia_seRechazan() {
        Integer idPedido = pedidoEnCoordinacion();
        assertThatThrownBy(() -> listaService.confirmar(new Listas.Confirmar(idPedido, null, null, null, null,
                List.of(new Listas.Celda(MoldeLista.NINO, "XL", conjunto, 21)), List.of()), null, coordinador))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("Niño");
        assertThatThrownBy(() -> listaService.confirmar(new Listas.Confirmar(idPedido, null, null, null, null,
                List.of(), List.of()), null, coordinador))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("vacía");
    }

    @Test
    void soloEnCoordinandoLista_laPrimeraVez() {
        var p = pedidoNuevo(5); // Registrado
        assertThatThrownBy(() -> listaService.confirmar(new Listas.Confirmar(p.idPedido(), null, null, null, null,
                List.of(new Listas.Celda(MoldeLista.HOMBRE, "S", conjunto, 5)), List.of()), null, coordinador))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("Coordinando Lista");
    }

    @Test
    void corregir_creaVersionNueva_conMotivo_sinBorrarLaAnterior_yNoCambiaLaHoja() {
        Integer idPedido = pedidoEnCoordinacion();
        var v1 = listaService.confirmar(new Listas.Confirmar(idPedido, null, null, null, null, ejemplo(), List.of()),
                new Archivos.Subido("lista.csv", "text/csv", "nombre;talla\nAna;M\n".getBytes()), coordinador);
        assertThat(v1.nombreRespaldo()).isEqualTo("lista.csv");

        var cambio = List.of(new Listas.Celda(MoldeLista.HOMBRE, "M", conjunto, 10),
                new Listas.Celda(MoldeLista.HOMBRE, "L", conjunto, 11));
        assertThatThrownBy(() -> listaService.confirmar(new Listas.Confirmar(idPedido, null, null, null, " ", cambio, List.of()),
                null, coordinador))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("qué se corrigió");

        Integer admin = idUsuarioPorEmail(ADMIN);
        var v2 = listaService.confirmar(new Listas.Confirmar(idPedido, null, null, null, "Pasaron todos a conjunto", cambio,
                List.of()), null, admin);
        assertThat(v2.version()).isEqualTo(2);
        assertThat(v2.nroHojaTrabajo()).isEqualTo(v1.nroHojaTrabajo());
        assertThat(v2.idArchivoRespaldo()).isEqualTo(v1.idArchivoRespaldo()); // conserva el Excel anterior
        assertThat(listaService.versiones(idPedido)).extracting(Listas.Version::version).containsExactly(2, 1);
        assertThat(listaService.versiones(idPedido).get(0).motivoCambio()).isEqualTo("Pasaron todos a conjunto");
        assertThat(listaService.version(idPedido, 1).cantidad(MoldeLista.HOMBRE, "M", soloPolera)).isEqualTo(2);
        assertThat(listaService.vigente(idPedido).orElseThrow().cantidad(MoldeLista.HOMBRE, "M", soloPolera)).isZero();
        assertThat(new String(listaService.respaldo(v1.idLista()).datos())).contains("Ana;M");
    }

    @Test
    void unaVersionGuardadaNoSeModifica_laBdLoImpide() {
        Integer idPedido = pedidoEnCoordinacion();
        var v1 = listaService.confirmar(new Listas.Confirmar(idPedido, null, null, null, null, ejemplo(), List.of()), null, coordinador);
        em.flush();
        assertThatThrownBy(() -> jdbc.update("UPDATE lista_confirmada SET tela = 'otra' WHERE id_lista = ?", v1.idLista()))
                .isInstanceOf(DataAccessException.class).hasMessageContaining("no se modifica");
    }

    @Test
    void elExcelDeRespaldoDebeSerUnaHojaDeCalculo() {
        Integer idPedido = pedidoEnCoordinacion();
        assertThatThrownBy(() -> listaService.confirmar(new Listas.Confirmar(idPedido, null, null, null, null, ejemplo(), List.of()),
                new Archivos.Subido("lista.xlsx", "application/octet-stream", "no soy un zip".getBytes()), coordinador))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("hojas de cálculo");
    }

    @Test
    void elCorteNecesitaLaListaConfirmada() {
        Integer idPedido = pedidoEnCoordinacion();
        var p = pedidoService.buscarPorId(idPedido);
        pagoService.registrar(new PagoRequest(idPedido, p.totalPedido().divide(BigDecimal.valueOf(2)), "Efectivo", null, null, null));
        Integer produccion = idEmpleadoPorEmail(PRODUCCION);
        assertThatThrownBy(() -> produccionService.iniciarEtapa(new IniciarEtapaRequest(idPedido, EtapaProduccion.values()[0], produccion, null)))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("lista confirmada");

        listaService.confirmar(new Listas.Confirmar(idPedido, null, null, null, null, ejemplo(), List.of()), null, coordinador);
        produccionService.iniciarEtapa(new IniciarEtapaRequest(idPedido, EtapaProduccion.values()[0], produccion, null));
        assertThat(pedidoService.buscarPorId(idPedido).estadoPedido()).isEqualTo(EstadoPedido.EN_PRODUCCION);
    }

    @Test
    void hojaDeTrabajoPdf_traeEncabezadoTallasObservacionesYTotales() throws Exception {
        Integer idPedido = pedidoEnCoordinacion();
        var l = listaService.confirmar(new Listas.Confirmar(idPedido, "Dry fit", "Polera Premium", "Cuello en V",
                null, ejemplo(), List.of(new Listas.Observacion(MoldeLista.HOMBRE, "L", "1 con manga larga"))), null, coordinador);
        String texto = new com.lowagie.text.pdf.parser.PdfTextExtractor(
                new com.lowagie.text.pdf.PdfReader(listaService.hojaDeTrabajoPdf(idPedido, null))).getTextFromPage(1);
        assertThat(texto).contains("HOJA DE TRABAJO", l.nroHojaTrabajo(), l.nroHoja(), "Carlos Medina", "Dry fit",
                "Polera Premium", "Diseño", "Ventas", "21 prendas", "Cuello en V", "HOMBRE", "Conjunto", "Solo polera",
                "1 con manga larga", "TOTAL GENERAL: 21 prendas", "Conjunto: 16", "Solo polera: 5");
        assertThat(texto).doesNotContain("MUJER");
    }

    // ------------------------------------------------------------------ V23: tallas editables

    private Listas.Talla tallaDe(MoldeLista m, String nombre) {
        return listaService.tallas(true).stream().filter(t -> t.molde() == m && t.nombre().equals(nombre)).findFirst().orElseThrow();
    }

    @Test
    void tallas_seAgreganEnCualquierMolde_yLuegoSeUsan() {
        var nueva = listaService.agregarTalla(MoldeLista.NINO, " 1 ");
        assertThat(nueva.nombre()).isEqualTo("1");
        assertThat(listaService.agregarTalla(MoldeLista.HOMBRE, "5xl").nombre()).isEqualTo("5XL"); // en mayusculas
        assertThat(listaService.tallas(false).stream().filter(t -> t.molde() == MoldeLista.NINO).map(Listas.Talla::nombre))
                .endsWith("1");
        assertThatThrownBy(() -> listaService.agregarTalla(MoldeLista.NINO, "16")).isInstanceOf(DuplicadoException.class);
        assertThatThrownBy(() -> listaService.agregarTalla(MoldeLista.MUJER, "MUY-LARGA-123")).isInstanceOf(ReglaDeNegocioException.class);

        Integer idPedido = pedidoEnCoordinacion();
        var l = listaService.confirmar(new Listas.Confirmar(idPedido, null, null, null, null, List.of(
                new Listas.Celda(MoldeLista.NINO, "1", conjunto, 11),
                new Listas.Celda(MoldeLista.HOMBRE, "5XL", conjunto, 10)), List.of()), null, coordinador);
        assertThat(l.cantidad(MoldeLista.NINO, "1", conjunto)).isEqualTo(11);
        assertThat(l.tallasDe(MoldeLista.HOMBRE)).endsWith("5XL");
        assertThat(tallaDe(MoldeLista.NINO, "1").usos()).isEqualTo(1);
        // usada: no se elimina, se oculta
        assertThatThrownBy(() -> listaService.eliminarTalla(nueva.idTalla()))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("ocúltala");
    }

    @Test
    void tallas_seOrdenan_ocultan_yEliminanSiNoSeUsaron() {
        var m = tallaDe(MoldeLista.HOMBRE, "M");
        listaService.moverTalla(m.idTalla(), true); // M sube antes que S
        assertThat(listaService.tallas(false).stream().filter(t -> t.molde() == MoldeLista.HOMBRE).map(Listas.Talla::nombre))
                .startsWith("XS", "M", "S", "L");
        listaService.moverTalla(tallaDe(MoldeLista.HOMBRE, "XS").idTalla(), true); // la primera no sube mas
        assertThat(listaService.tallas(false).stream().filter(t -> t.molde() == MoldeLista.HOMBRE).findFirst().orElseThrow().nombre())
                .isEqualTo("XS");

        var xs = tallaDe(MoldeLista.MUJER, "XS");
        listaService.mostrarTalla(xs.idTalla(), false);
        assertThat(listaService.tallas(false)).extracting(Listas.Talla::idTalla).doesNotContain(xs.idTalla());
        assertThat(listaService.tallas(true)).extracting(Listas.Talla::idTalla).contains(xs.idTalla());
        // oculta: no se usa en una lista nueva
        Integer idPedido = pedidoEnCoordinacion();
        assertThatThrownBy(() -> listaService.confirmar(new Listas.Confirmar(idPedido, null, null, null, null,
                List.of(new Listas.Celda(MoldeLista.MUJER, "XS", conjunto, 21)), List.of()), null, coordinador))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("oculta");

        var nueva = listaService.agregarTalla(MoldeLista.MUJER, "6XL");
        listaService.eliminarTalla(nueva.idTalla());
        assertThat(listaService.tallas(true)).extracting(Listas.Talla::idTalla).doesNotContain(nueva.idTalla());
    }

    @Test
    void renombrarUnaTalla_noCambiaLasListasYaConfirmadas_yLaCorreccionLaConserva() {
        Integer idPedido = pedidoEnCoordinacion();
        listaService.confirmar(new Listas.Confirmar(idPedido, null, null, null, null, ejemplo(), List.of()), null, coordinador);
        listaService.renombrarTalla(tallaDe(MoldeLista.HOMBRE, "L").idTalla(), "G");
        assertThatThrownBy(() -> listaService.renombrarTalla(tallaDe(MoldeLista.HOMBRE, "G").idTalla(), "m"))
                .isInstanceOf(DuplicadoException.class);

        var v1 = listaService.vigente(idPedido).orElseThrow();
        assertThat(v1.cantidad(MoldeLista.HOMBRE, "L", conjunto)).isEqualTo(8); // conserva el nombre de entonces
        assertThat(v1.tallasDe(MoldeLista.HOMBRE)).contains("G", "L");
        // la correccion puede seguir usando "L" porque estaba en la version anterior
        var v2 = listaService.confirmar(new Listas.Confirmar(idPedido, null, null, null, "una talla mas", ejemplo(), List.of()),
                null, coordinador);
        assertThat(v2.cantidad(MoldeLista.HOMBRE, "L", soloPolera)).isEqualTo(3);
    }

    @Test
    void tiposDePrenda_seAgreganSinRepetir() {
        var nuevo = listaService.agregarTipoDePrenda("  Solo buzo ");
        assertThat(nuevo.nombre()).isEqualTo("Solo buzo");
        assertThat(listaService.tiposDePrenda()).extracting(Listas.TipoPrenda::nombre).endsWith("Solo buzo");
        assertThatThrownBy(() -> listaService.agregarTipoDePrenda("solo POLERA")).isInstanceOf(DuplicadoException.class);
    }

    @Test
    void reporte_unidadesPorTallaYTipo_filtrablePorLineaYCliente() {
        LocalDate hoy = LocalDate.now(ZoneId.of("America/La_Paz"));
        var antes = listaService.unidades(hoy, hoy, null, null);
        Integer idPedido = pedidoEnCoordinacion();
        listaService.confirmar(new Listas.Confirmar(idPedido, null, null, null, null, ejemplo(), List.of()), null, coordinador);

        var r = listaService.unidades(hoy, hoy, null, null);
        assertThat(r.total()).isEqualTo(antes.total() + 21);
        assertThat(r.pedidos()).isEqualTo(antes.pedidos() + 1);
        assertThat(r.filas()).anySatisfy(f -> {
            assertThat(f.molde()).isEqualTo(MoldeLista.HOMBRE);
            assertThat(f.talla()).isEqualTo("L");
            assertThat(f.tipoPrenda()).isEqualTo("Solo polera");
            assertThat(f.unidades()).isGreaterThanOrEqualTo(3);
        });
        // filtros: otra linea u otro cliente no lo cuentan
        assertThat(listaService.unidades(hoy, hoy, "Linea que no existe", null).total()).isZero();
        Integer cliente = idClientePorNombre("Carlos Medina");
        assertThat(listaService.unidades(hoy, hoy, "Premium", cliente).total()).isGreaterThanOrEqualTo(21);
        assertThatThrownBy(() -> listaService.unidades(hoy, hoy.minusDays(1), null, null))
                .isInstanceOf(ReglaDeNegocioException.class);
    }
}
