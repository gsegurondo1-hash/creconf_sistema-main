package com.creconf.backend.service;

import com.creconf.backend.IntegracionBase;
import com.creconf.backend.dto.Comerciales;
import com.creconf.backend.dto.CotizacionRequest;
import com.creconf.backend.dto.CotizacionResponse;
import com.creconf.backend.dto.DetallePedidoRequest;
import com.creconf.backend.dto.ProductoRequest;
import com.creconf.backend.dto.VarianteProductoRequest;
import com.creconf.backend.exception.DuplicadoException;
import com.creconf.backend.exception.ReglaDeNegocioException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Fase 3.3b (V20): proformas Personalizado/STRIVO, ajuste por talla, promociones, alianzas y PDF. */
class ProformasIT extends IntegracionBase {

    @Autowired CotizacionService cotizacionService;
    @Autowired ConveniosService conveniosService;
    @Autowired ProductoService productoService;
    @Autowired VarianteProductoService varianteService;

    private final LocalDate hoy = LocalDate.now(com.creconf.backend.config.TiempoConfig.ZONA_BOLIVIA);
    private Integer cliente;
    private Integer poleraS;   // Polera Premium S con precio de talla 110 (base 130, -20)
    private Integer combo;     // COM-002 (STRIVO, a pedido, 225)

    @BeforeEach
    void datos() {
        cliente = idClientePorNombre("Club Deportivo Oriente");
        poleraS = idVariante("Polera Premium", "S");
        Integer idPolera = jdbc.queryForObject("SELECT id_producto FROM producto WHERE nombre = 'Polera Premium'", Integer.class);
        productoService.fijarPrecioTalla(idPolera, "S", new BigDecimal("110"));
        combo = jdbc.queryForObject("""
                SELECT v.id_variante FROM variante_producto v JOIN producto p ON p.id_producto = v.id_producto
                WHERE p.codigo = 'COM-002'""", Integer.class);
    }

    private List<DetallePedidoRequest> lineas() {
        return List.of(new DetallePedidoRequest(poleraS, 10, null, null), new DetallePedidoRequest(combo, 5, null, null));
    }

    private CotizacionResponse cotizar(String tipo, List<DetallePedidoRequest> lineas, List<Integer> promos) {
        return cotizacionService.cotizar(new CotizacionRequest(cliente, idEmpleadoPorEmail(VENTAS), lineas, tipo, promos),
                idUsuarioPorEmail(VENTAS));
    }

    private Integer promo(String nombre, String tipo, String valor, String sentido, String aplica, LocalDate desde, LocalDate hasta) {
        return conveniosService.crearPromocion(new Comerciales.PromocionRequest(nombre, tipo, new BigDecimal(valor), sentido,
                aplica, desde, hasta), idUsuarioPorEmail("admin@creconf.com")).idPromocion();
    }

    @Test
    void personalizado_conVentaCruzada_yAjusteDeTallaEnCadaLinea() {
        var c = cotizar("Personalizado", lineas(), null);

        assertThat(c.tipo()).isEqualTo("Personalizado");
        assertThat(c.subtotal()).isEqualByComparingTo("2225"); // 10 x 110 + 5 x 225
        assertThat(c.total()).isEqualByComparingTo("2225");
        assertThat(c.lineas()).anySatisfy(l -> {
            assertThat(l.talla()).isEqualTo("S");
            assertThat(l.precioBase()).isEqualByComparingTo("130");
            assertThat(l.ajusteTalla()).isEqualByComparingTo("-20");
            assertThat(l.precioUnitario()).isEqualByComparingTo("110");
        });
        assertThat(c.lineas()).anySatisfy(l -> assertThat(l.marca()).isEqualTo("STRIVO")); // el combo STRIVO entra
        assertThat(c.prendas()).isEqualTo(15);
    }

    @Test
    void promocionesVigentes_yAlianzaDelCliente_calculanElTotal() {
        Integer diezPorCiento = promo("Aniversario", "Porcentaje", "10", "Descuento", "Por documento", hoy.minusDays(1), hoy.plusDays(5));
        Integer flash = promo("Promo flash 3 días", "Monto", "15", "Recargo", "Por prenda", hoy, hoy);
        var club = conveniosService.crearAlianza(new Comerciales.AlianzaRequest("Club Oriente Petrolero", new BigDecimal("20"),
                hoy.minusMonths(1), null, "Auspicio temporada 2026"));
        conveniosService.asignarAlianza(cliente, club.idAlianza(), idUsuarioPorEmail("admin@creconf.com"));

        var c = cotizar("Personalizado", lineas(), List.of(diezPorCiento, flash));

        assertThat(c.totalPromociones()).isEqualByComparingTo("2.50");  // -222.50 + 15 x 15
        assertThat(c.descuentoAlianza()).isEqualByComparingTo("445.50"); // 20% de 2227.50
        assertThat(c.total()).isEqualByComparingTo("1782.00");
        assertThat(c.alianza()).isEqualTo("Club Oriente Petrolero");
        assertThat(c.alianzaAplicadaPor()).isEqualTo(
                jdbc.queryForObject("SELECT nombre FROM usuario WHERE email = ?", String.class, VENTAS));
        assertThat(c.promociones()).extracting(CotizacionResponse.PromocionAplicada::resumen)
                .containsExactlyInAnyOrder("−10%", "+Bs 15 por prenda");
        assertThat(conveniosService.alianzas()).anySatisfy(a -> assertThat(a.clientes()).isEqualTo(1));
    }

    @Test
    void promocionVencidaOFutura_noSeOfrece_niSeAplica() {
        Integer vencida = promo("Vieja", "Monto", "50", "Descuento", "Por documento", hoy.minusDays(10), hoy.minusDays(1));
        Integer futura = promo("Navidad", "Porcentaje", "5", "Descuento", "Por documento", hoy.plusDays(10), hoy.plusDays(20));

        assertThat(conveniosService.promocionesVigentes()).extracting(Comerciales.Promocion::idPromocion)
                .doesNotContain(vencida, futura);
        assertThatThrownBy(() -> cotizar("Personalizado", lineas(), List.of(vencida)))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("no está vigente");
        assertThatThrownBy(() -> cotizar("Personalizado", lineas(), List.of(futura))).hasMessageContaining("no está vigente");
        assertThatThrownBy(() -> promo("Al revés", "Monto", "5", "Descuento", "Por documento", hoy, hoy.minusDays(1)))
                .hasMessageContaining("antes de empezar");
    }

    @Test
    void alianzaDeshabilitadaOVencida_noSeAplica() {
        var club = conveniosService.crearAlianza(new Comerciales.AlianzaRequest("Club Blooming", new BigDecimal("50"),
                hoy.minusYears(1), hoy.minusDays(1), null));
        conveniosService.asignarAlianza(cliente, club.idAlianza(), null);
        assertThat(cotizar("Personalizado", lineas(), null).descuentoAlianza()).isEqualByComparingTo("0");
        assertThatThrownBy(() -> conveniosService.crearAlianza(new Comerciales.AlianzaRequest("club blooming",
                new BigDecimal("5"), hoy, null, null))).isInstanceOf(DuplicadoException.class);
    }

    @Test
    void proformaStrivo_soloPrendasStrivoPorUnidad() {
        assertThatThrownBy(() -> cotizar("STRIVO", lineas(), null))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("solo prendas STRIVO por unidad");

        Integer tipoPolera = jdbc.queryForObject("SELECT id_tipo_producto FROM tipo_producto WHERE nombre = 'Polera'", Integer.class);
        var exclusiva = productoService.crear(new ProductoRequest(tipoPolera, "Polera 1ra Exclusiva", null, null,
                new BigDecimal("160"), "BOB", "STRIVO", "STR-900", "Por unidad", "1ra Exclusiva"));
        Integer rojaL = varianteService.crear(new VarianteProductoRequest(exclusiva.idProducto(), "L", "Rojo", BigDecimal.ZERO))
                .getIdVariante();
        var c = cotizar("STRIVO", List.of(new DetallePedidoRequest(rojaL, 1, null, null)), null);
        assertThat(c.tipo()).isEqualTo("STRIVO");
        assertThat(c.total()).isEqualByComparingTo("160");
    }

    @Test
    void pdf_muestraLosDescuentosConSignoMenos() throws Exception {
        Integer diez = promo("Aniversario", "Porcentaje", "10", "Descuento", "Por documento", hoy, hoy);
        var club = conveniosService.crearAlianza(new Comerciales.AlianzaRequest("Club Real Santa Cruz", new BigDecimal("20"),
                hoy, null, null));
        conveniosService.asignarAlianza(cliente, club.idAlianza(), null);
        var c = cotizar("Personalizado", lineas(), List.of(diez));

        String texto = new com.lowagie.text.pdf.parser.PdfTextExtractor(
                new com.lowagie.text.pdf.PdfReader(cotizacionService.pdf(c.idCotizacion()))).getTextFromPage(1);
        assertThat(texto).contains(c.nroProforma(), "Club Deportivo Oriente", "-222,50", "(-10%)", "-400,50", "1.602,00");
    }

    @Test
    void pdf_seGenera_yLasRecientesSeListan() {
        var c = cotizar("Personalizado", lineas(), null);
        byte[] pdf = cotizacionService.pdf(c.idCotizacion());
        assertThat(new String(pdf, 0, 5)).isEqualTo("%PDF-");
        assertThat(pdf.length).isGreaterThan(1000);
        assertThat(cotizacionService.recientes(5)).extracting(CotizacionResponse::idCotizacion).contains(c.idCotizacion());
    }
}
