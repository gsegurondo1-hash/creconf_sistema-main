package com.creconf.backend.service;

import com.creconf.backend.IntegracionBase;
import com.creconf.backend.dto.ProductoRequest;
import com.creconf.backend.dto.ProductoResponse;
import com.creconf.backend.dto.Strivo;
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

/** Fase 3.3a (V19): marca STRIVO, portafolio, precio por talla, stock y venta directa. */
class StrivoIT extends IntegracionBase {

    @Autowired ProductoService productoService;
    @Autowired VarianteProductoService varianteService;
    @Autowired StrivoService strivoService;

    private Integer rojaL;     // 1ra Exclusiva roja talla L (160 Bs)
    private Integer rojaNino;  // talla 10 (niño, -20 Bs)

    private Integer tipoPolera() {
        return jdbc.queryForObject("SELECT id_tipo_producto FROM tipo_producto WHERE nombre = 'Polera'", Integer.class);
    }

    @BeforeEach
    void exclusiva() {
        ProductoResponse p = productoService.crear(new ProductoRequest(tipoPolera(), "Polera 1ra Exclusiva", null, null,
                new BigDecimal("160"), "BOB", "STRIVO", "str-001", "Por unidad", "1ra Exclusiva"));
        rojaL = varianteService.crear(new VarianteProductoRequest(p.idProducto(), "L", "Rojo", BigDecimal.ZERO)).getIdVariante();
        rojaNino = varianteService.crear(new VarianteProductoRequest(p.idProducto(), "10", "Rojo", BigDecimal.ZERO)).getIdVariante();
        productoService.fijarPrecioTalla(p.idProducto(), "10", new BigDecimal("140"));
    }

    private Strivo.Venta vender(String metodo, String qr, Strivo.LineaVenta... lineas) {
        return strivoService.vender(new Strivo.VentaRequest(null, metodo, qr, null, List.of(lineas)), null,
                idEmpleadoPorEmail(VENTAS), idUsuarioPorEmail(VENTAS));
    }

    private int stock(Integer idVariante) {
        return strivoService.existencias(null, false).stream().filter(e -> e.idVariante().equals(idVariante))
                .findFirst().orElseThrow().cantidad();
    }

    @Test
    void portafolio_cargadoConSusMarcas() {
        assertThat(jdbc.queryForObject("SELECT count(*) FROM producto WHERE codigo LIKE 'COM-00%'", Integer.class)).isEqualTo(9);
        assertThat(jdbc.queryForObject("SELECT precio_base FROM producto WHERE codigo = 'COM-003'", BigDecimal.class))
                .isEqualByComparingTo("240");
        assertThat(jdbc.queryForObject("SELECT marca FROM producto WHERE codigo = 'COM-002'", String.class)).isEqualTo("STRIVO");
        assertThat(jdbc.queryForObject("SELECT marca FROM producto WHERE codigo = 'COM-008'", String.class)).isEqualTo("CRECONF");
    }

    @Test
    void codigo_seGuardaEnMayusculas_yEsUnico() {
        assertThat(jdbc.queryForObject("SELECT codigo FROM producto WHERE nombre = 'Polera 1ra Exclusiva'", String.class))
                .isEqualTo("STR-001");
        assertThatThrownBy(() -> productoService.crear(new ProductoRequest(tipoPolera(), "Otra", null, null,
                new BigDecimal("10"), "BOB", "CRECONF", "com-001", "A pedido", null)))
                .isInstanceOf(DuplicadoException.class).hasMessageContaining("COM-001");
    }

    @Test
    void soloStrivo_seVendePorUnidad() {
        assertThatThrownBy(() -> productoService.crear(new ProductoRequest(tipoPolera(), "Polera suelta", "Estándar", null,
                new BigDecimal("90"), "BOB", "CRECONF", null, "Por unidad", null)))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("Solo las prendas STRIVO");
        Integer poleraEstandar = idVariante("Polera Estándar", "M");
        assertThatThrownBy(() -> strivoService.ingresar(poleraEstandar, 5, null, null))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("no es una prenda STRIVO");
    }

    @Test
    void precioPorTalla_ninoMenos20_yNuncaNegativo() {
        Integer idProducto = jdbc.queryForObject("SELECT id_producto FROM producto WHERE codigo = 'STR-001'", Integer.class);
        var precios = productoService.preciosPorTalla(idProducto);
        assertThat(precios).anySatisfy(t -> {
            assertThat(t.talla()).isEqualTo("10");
            assertThat(t.precio()).isEqualByComparingTo("140");
            assertThat(t.ajuste()).isEqualByComparingTo("-20");
        });
        assertThatThrownBy(() -> productoService.fijarPrecioTalla(idProducto, "10", new BigDecimal("-1")))
                .isInstanceOf(ReglaDeNegocioException.class);
        // bajar el precio base por debajo de 20 dejaria la talla 10 en negativo
        assertThatThrownBy(() -> productoService.actualizar(idProducto, new ProductoRequest(tipoPolera(), "Polera 1ra Exclusiva",
                null, null, new BigDecimal("10"), "BOB", "STRIVO", "STR-001", "Por unidad", "1ra Exclusiva")))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("negativo");
    }

    @Test
    void venta_descuentaStock_conElPrecioDeCadaTalla() {
        strivoService.ingresar(rojaL, 5, "Llegaron del taller", idUsuarioPorEmail(ALMACEN));
        strivoService.ingresar(rojaNino, 3, null, idUsuarioPorEmail(ALMACEN));

        var v = vender("Efectivo", null, new Strivo.LineaVenta(rojaL, 1), new Strivo.LineaVenta(rojaNino, 2));

        assertThat(v.nroVenta()).startsWith("VTA-" + LocalDate.now().getYear() + "-");
        assertThat(v.total()).isEqualByComparingTo("440"); // 160 + 2 x 140
        assertThat(v.estado()).isEqualTo("Pagada");
        assertThat(stock(rojaL)).isEqualTo(4);
        assertThat(stock(rojaNino)).isEqualTo(1);
        assertThat(strivoService.movimientos(rojaL)).extracting(Strivo.Movimiento::tipo).containsExactly("Salida", "Entrada");
    }

    @Test
    void sinStockSuficiente_noSeVende() {
        strivoService.ingresar(rojaL, 1, null, null);
        assertThatThrownBy(() -> vender("Efectivo", null, new Strivo.LineaVenta(rojaL, 2)))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("hay 1 y se piden 2");
        assertThat(stock(rojaL)).isEqualTo(1);
    }

    @Test
    void qr_pideComprobante_yAnularDevuelveElStock() {
        strivoService.ingresar(rojaL, 2, null, null);
        assertThatThrownBy(() -> vender("QR", " ", new Strivo.LineaVenta(rojaL, 1)))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("comprobante");

        var v = vender("QR", "QR-STR-1", new Strivo.LineaVenta(rojaL, 2));
        assertThat(stock(rojaL)).isZero();
        assertThatThrownBy(() -> strivoService.anular(v.idVenta(), " ", null)).isInstanceOf(ReglaDeNegocioException.class);

        var anulada = strivoService.anular(v.idVenta(), "El cliente devolvió las prendas", null);
        assertThat(anulada.anulada()).isTrue();
        assertThat(stock(rojaL)).isEqualTo(2);
        assertThatThrownBy(() -> strivoService.anular(v.idVenta(), "otra vez", null)).hasMessageContaining("ya estaba anulada");
    }

    @Test
    void stockMinimo_marcaLoQueHayQueReponer() {
        strivoService.ingresar(rojaL, 3, null, null);
        strivoService.fijarMinimo(rojaL, 5);
        assertThat(strivoService.existencias(null, true)).extracting(Strivo.Existencia::idVariante).contains(rojaL);
        strivoService.retirar(rojaL, 1, "Muestra para el showroom", null);
        assertThat(stock(rojaL)).isEqualTo(2);
        assertThatThrownBy(() -> strivoService.retirar(rojaL, 1, "", null)).hasMessageContaining("motivo");
        assertThat(strivoService.existencias("exclusiva roj", false)).isNotEmpty();
    }
}
