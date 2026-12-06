package com.creconf.backend.service;

import com.creconf.backend.IntegracionBase;
import com.creconf.backend.dto.*;
import com.creconf.backend.entity.*;
import com.creconf.backend.exception.RecursoNoEncontradoException;
import com.creconf.backend.exception.ReglaDeNegocioException;
import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.*;

/** Ciclo 4: compras, movimientos, consumo por produccion, ficha tecnica y stock de producto. */
class InventarioIT extends IntegracionBase {

    @Autowired CompraService compraService;
    @Autowired InventarioService inventarioService;
    @Autowired FichaTecnicaService fichaTecnicaService;
    @Autowired StockProductoService stockProductoService;
    @Autowired ProveedorService proveedorService;

    private Integer almacen() { return idUsuarioPorEmail(ALMACEN); }

    private Integer proveedor(String nombre) {
        return jdbc.queryForObject("SELECT id_proveedor FROM proveedor WHERE nombre = ?", Integer.class, nombre);
    }

    private CompraResponse comprar(String sku, String cantidad, String costo) {
        return compraService.registrar(new CompraRequest(proveedor("Textiles Bolivia SRL"), almacen(), null, null, "F-1",
                List.of(new DetalleCompraRequest(idInsumo(sku), new BigDecimal(cantidad), new BigDecimal(costo)))));
    }

    // ------------------------------------------------------------------ compras

    @Test
    void compra_calculaTotalIngresaAlInventarioYQuedaTrazada() {
        var c = compraService.registrar(new CompraRequest(proveedor("Textiles Bolivia SRL"), almacen(), null, null, " F-001 ",
                List.of(new DetalleCompraRequest(idInsumo("SKU-TEL-002"), new BigDecimal("50"), new BigDecimal("18.50")),
                        new DetalleCompraRequest(idInsumo("SKU-HIL-001"), new BigDecimal("20"), new BigDecimal("12")))));

        assertThat(c.totalCompra()).isEqualByComparingTo("1165.00"); // 925 + 240, calculado por la BD
        assertThat(c.totalEnBolivianos()).isEqualByComparingTo("1165.00");
        assertThat(c.moneda()).isEqualTo("BOB");
        assertThat(c.referenciaFactura()).isEqualTo("F-001");
        assertThat(c.detalles()).extracting(DetalleCompraResponse::subtotal)
                .usingElementComparator(BigDecimal::compareTo).containsExactly(new BigDecimal("925"), new BigDecimal("240"));

        assertThat(existencias("SKU-TEL-002")).isEqualByComparingTo("62");   // 12 + 50
        assertThat(existencias("SKU-HIL-001")).isEqualByComparingTo("80");   // 60 + 20

        var kardex = inventarioService.kardex(idInsumo("SKU-TEL-002"));
        assertThat(kardex.movimientos().get(0).idCompra()).isEqualTo(c.idCompra());
        assertThat(kardex.movimientos().get(0).saldo()).isEqualByComparingTo("62");
    }

    @Test
    void compraEnDolares_exigeTipoDeCambioYReportaTotalEnBolivianos() {
        var sinTc = new CompraRequest(proveedor("Tela Premium SA"), almacen(), "USD", null, null,
                List.of(new DetalleCompraRequest(idInsumo("SKU-TEL-001"), new BigDecimal("100"), new BigDecimal("2.50"))));
        assertThatThrownBy(() -> compraService.registrar(sinTc))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("tipo de cambio");

        var c = compraService.registrar(new CompraRequest(proveedor("Tela Premium SA"), almacen(), "USD",
                new BigDecimal("6.96"), null,
                List.of(new DetalleCompraRequest(idInsumo("SKU-TEL-001"), new BigDecimal("100"), new BigDecimal("2.50")))));
        assertThat(c.totalCompra()).isEqualByComparingTo("250");
        assertThat(c.totalEnBolivianos()).isEqualByComparingTo("1740");
    }

    @Test
    void compra_rechazaInsumoRepetidoYProveedorDeshabilitado() {
        Integer tela = idInsumo("SKU-TEL-001");
        assertThatThrownBy(() -> compraService.registrar(new CompraRequest(proveedor("Tela Premium SA"), almacen(), null, null, null,
                List.of(new DetalleCompraRequest(tela, BigDecimal.ONE, BigDecimal.ONE),
                        new DetalleCompraRequest(tela, BigDecimal.ONE, BigDecimal.ONE)))))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("mas de una linea");

        proveedorService.deshabilitar(proveedor("Tela Premium SA"));
        assertThatThrownBy(() -> compraService.registrar(new CompraRequest(proveedor("Tela Premium SA"), almacen(), null, null, null,
                List.of(new DetalleCompraRequest(tela, BigDecimal.ONE, BigDecimal.ONE)))))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("deshabilitado");
    }

    // ------------------------------------------------------------------ ajustes manuales

    @Test
    void ajusteManual_validaStockMotivoYElKardexCuadra() {
        Integer hilo = idInsumo("SKU-HIL-001"); // 60 conos
        assertThatThrownBy(() -> inventarioService.registrarMovimiento(new MovimientoRequest(hilo, almacen(),
                TipoMovimiento.SALIDA, new BigDecimal("61"), "conteo")))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("hay 60.00 Conos");
        assertThatThrownBy(() -> inventarioService.registrarMovimiento(new MovimientoRequest(hilo, almacen(),
                TipoMovimiento.SALIDA, new BigDecimal("1"), "  ")))
                .isInstanceOf(ConstraintViolationException.class);

        var s = inventarioService.registrarMovimiento(new MovimientoRequest(hilo, almacen(),
                TipoMovimiento.SALIDA, new BigDecimal("5"), "conos humedecidos"));
        assertThat(s.saldo()).isEqualByComparingTo("55");
        var e = inventarioService.registrarMovimiento(new MovimientoRequest(hilo, almacen(),
                TipoMovimiento.ENTRADA, new BigDecimal("2"), "aparecieron en deposito"));
        assertThat(e.saldo()).isEqualByComparingTo("57");

        var k = inventarioService.kardex(hilo);
        assertThat(k.existenciasActuales()).isEqualByComparingTo("57");
        assertThat(k.movimientos()).extracting(MovimientoResponse::saldo)
                .usingElementComparator(BigDecimal::compareTo).containsExactly(new BigDecimal("57"), new BigDecimal("55"));
        assertThat(k.movimientos().get(0).nombreUsuario()).isEqualTo("Almacén");
    }

    @Test
    void salidaQueDejaStockBajo_dejaAlertaEnLaBitacora() {
        Integer hilo = idInsumo("SKU-HIL-001"); // 60, minimo 8
        inventarioService.registrarMovimiento(new MovimientoRequest(hilo, almacen(), TipoMovimiento.SALIDA,
                new BigDecimal("55"), "uso extraordinario"));
        Integer alertas = jdbc.queryForObject("""
                SELECT COUNT(*) FROM bitacora WHERE tabla_afectada = 'insumo' AND accion = 'ALERTA'
                AND registro_afectado = ? AND datos_nuevos->>'mensaje' = 'Stock bajo'""", Integer.class, hilo);
        assertThat(alertas).isEqualTo(1);
    }

    // ------------------------------------------------------------------ consumo por produccion

    @Test
    void iniciarCorte_descuentaElMaterialDeLaFichaTecnica() {
        var p = pedidoListoParaCortar("Polera Premium", 10); // 0.65 m x 1.05 merma x 10 = 6.825 -> 6.83
        assertThat(inventarioService.requerimientosDePedido(p.idPedido()))
                .singleElement().satisfies(r -> {
                    assertThat(r.codigoSku()).isEqualTo("SKU-TEL-001");
                    assertThat(r.requerido()).isEqualByComparingTo("6.83");
                    assertThat(r.faltante()).isEqualByComparingTo("0");
                });

        produccionService.iniciarEtapa(new IniciarEtapaRequest(p.idPedido(), EtapaProduccion.CORTE,
                idEmpleadoPorEmail(PRODUCCION), null));

        assertThat(existencias("SKU-TEL-001")).isEqualByComparingTo("173.17"); // 180 - 6.83
        var ultimo = inventarioService.kardex(idInsumo("SKU-TEL-001")).movimientos().get(0);
        assertThat(ultimo.tipo()).isEqualTo(TipoMovimiento.SALIDA);
        assertThat(ultimo.nroHojaPedido()).isEqualTo(p.nroHoja());
        assertThat(ultimo.nombreUsuario()).isEqualTo("Producción");

        assertThatThrownBy(() -> inventarioService.consumirParaProduccion(p.idPedido(), almacen()))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("ya fue descontado");
    }

    @Test
    void sinMaterial_elCorteNoEmpieza_yConLaCompraSi() {
        var p = pedidoListoParaCortar("Polera Élite", 10); // tinta: 0.10 x 1.02 x 10 = 1.02 L; hay 0
        Integer produccion = idEmpleadoPorEmail(PRODUCCION);

        assertThatThrownBy(() -> produccionService.iniciarEtapa(new IniciarEtapaRequest(p.idPedido(), EtapaProduccion.CORTE, produccion, null)))
                .isInstanceOf(ReglaDeNegocioException.class)
                .hasMessageContaining("No alcanza el material")
                .hasMessageContaining("Tinta Sublimación (faltan 1.02 Litros");
        assertThat(pedidoService.buscarPorId(p.idPedido()).estadoPedido()).isEqualTo(EstadoPedido.COORDINANDO_LISTA);

        comprar("SKU-TIN-001", "10", "85");
        var corte = produccionService.iniciarEtapa(new IniciarEtapaRequest(p.idPedido(), EtapaProduccion.CORTE, produccion, null));
        assertThat(corte.estadoPedido()).isEqualTo(EstadoPedido.EN_PRODUCCION);
        assertThat(existencias("SKU-TIN-001")).isEqualByComparingTo("8.98");
    }

    @Test
    void necesidadesDeCompra_sumanPedidosSinCortarYElColchonMinimo() {
        pedidoNuevo("Polera Estándar", 30); // algodon: 0.60 x 1.05 x 30 = 18.90 m; hay 12, minimo 15
        var lista = inventarioService.necesidadesDeCompra();

        assertThat(lista).anySatisfy(r -> {
            assertThat(r.codigoSku()).isEqualTo("SKU-TEL-002");
            assertThat(r.requerido()).isEqualByComparingTo("18.90");
            assertThat(r.faltante()).isEqualByComparingTo("6.90");
            assertThat(r.sugerenciaCompra()).isEqualByComparingTo("21.90"); // 18.90 + 15 - 12
        });
        assertThat(lista).anySatisfy(r -> {           // agotada aunque ningun pedido la pida
            assertThat(r.codigoSku()).isEqualTo("SKU-TIN-001");
            assertThat(r.sugerenciaCompra()).isEqualByComparingTo("5");
        });
        assertThat(lista.get(0).codigoSku()).isEqualTo("SKU-TEL-002"); // lo que falta de verdad va primero
        assertThat(lista).noneMatch(r -> r.codigoSku().equals("SKU-TEL-001")); // hay de sobra
    }

    // ------------------------------------------------------------------ ficha tecnica

    @Test
    void fichaTecnica_seDefineActualizaYQuita() {
        Integer premium = jdbc.queryForObject("SELECT id_producto FROM producto WHERE nombre = 'Polera Premium'", Integer.class);
        var actualizada = fichaTecnicaService.definir(new FichaTecnicaRequest(premium, idInsumo("SKU-TEL-001"),
                new BigDecimal("0.70"), new BigDecimal("4"), "talla promedio"));
        assertThat(actualizada.cantidadConMerma()).isEqualByComparingTo("0.728");
        var hilo = fichaTecnicaService.definir(new FichaTecnicaRequest(premium, idInsumo("SKU-HIL-001"),
                new BigDecimal("0.05"), null, null));

        assertThat(fichaTecnicaService.listarPorProducto(premium)).extracting(FichaTecnicaResponse::codigoSku)
                .containsExactly("SKU-TEL-001", "SKU-HIL-001"); // la de tela se actualizo, no se duplico

        fichaTecnicaService.quitar(hilo.idFichaTecnica());
        assertThat(fichaTecnicaService.listarPorProducto(premium)).hasSize(1);
        assertThatThrownBy(() -> fichaTecnicaService.quitar(hilo.idFichaTecnica()))
                .isInstanceOf(RecursoNoEncontradoException.class);
    }

    // ------------------------------------------------------------------ stock de producto terminado

    @Test
    void sobrantes_soloDePedidosProducidosYSeRetiranHastaCero() {
        Integer premium = jdbc.queryForObject("SELECT id_producto FROM producto WHERE nombre = 'Polera Premium'", Integer.class);
        var enCurso = pedidoNuevo(3);
        assertThatThrownBy(() -> stockProductoService.registrar(new StockProductoRequest(premium, null,
                TipoAlmacen.SOBRANTE_PRODUCCION, 2, false, null, null, null)))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("de que pedido");
        assertThatThrownBy(() -> stockProductoService.registrar(new StockProductoRequest(premium, enCurso.idPedido(),
                TipoAlmacen.SOBRANTE_PRODUCCION, 2, false, null, null, null)))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("aun no termino");

        Integer demo = jdbc.queryForObject("SELECT id_pedido FROM pedido WHERE nro_hoja = 'PED-2026-0001'", Integer.class);
        var s = stockProductoService.registrar(new StockProductoRequest(premium, demo, TipoAlmacen.SOBRANTE_PRODUCCION,
                3, true, new BigDecimal("90"), " Estante B ", "sobraron 3 al contar"));
        assertThat(s.nroHojaPedidoOrigen()).isEqualTo("PED-2026-0001");
        assertThat(s.ubicacionAlmacen()).isEqualTo("Estante B");

        assertThat(stockProductoService.retirar(s.idStockProducto(), 2).cantidad()).isEqualTo(1);
        assertThatThrownBy(() -> stockProductoService.retirar(s.idStockProducto(), 5))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("Solo hay 1");
        assertThat(stockProductoService.retirar(s.idStockProducto(), 1).cantidad()).isZero();
        assertThat(stockProductoService.listar(TipoAlmacen.SOBRANTE_PRODUCCION))
                .noneMatch(x -> x.idStockProducto().equals(s.idStockProducto()));

        var muestra = stockProductoService.registrar(new StockProductoRequest(premium, null,
                TipoAlmacen.MUESTRA_EXHIBICION, 1, false, null, "Vitrina", null));
        assertThat(stockProductoService.listar(null)).extracting(StockProductoResponse::idStockProducto)
                .contains(muestra.idStockProducto());
    }
}
