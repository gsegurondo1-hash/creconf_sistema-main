package com.creconf.backend.service;

import com.creconf.backend.IntegracionBase;
import com.creconf.backend.config.TiempoConfig;
import com.creconf.backend.dto.CompraRequest;
import com.creconf.backend.dto.DetalleCompraRequest;
import com.creconf.backend.exception.RecursoNoEncontradoException;
import com.creconf.backend.exception.ReglaDeNegocioException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Sexto ciclo, CU30: historial de compras por proveedor (solo lectura). */
class HistorialComprasIT extends IntegracionBase {

    @Autowired CompraService compraService;

    private final LocalDate hoy = LocalDate.now(TiempoConfig.ZONA_BOLIVIA);

    private Integer proveedor(String nombre) {
        return jdbc.queryForObject("SELECT id_proveedor FROM proveedor WHERE nombre = ?", Integer.class, nombre);
    }

    private void comprar(Integer idProveedor, String sku, String cantidad, String costo) {
        compraService.registrar(new CompraRequest(idProveedor, idUsuarioPorEmail(ALMACEN), null, null, null,
                List.of(new DetalleCompraRequest(idInsumo(sku), new BigDecimal(cantidad), new BigDecimal(costo)))));
    }

    @Test
    void historial_listaLasComprasDelProveedorConSuTotal_ySoloDeEse() {
        Integer a = proveedor("Textiles Bolivia SRL");
        Integer b = proveedor("Tela Premium SA");
        var antes = compraService.historialPorProveedor(a, hoy.minusDays(1), hoy.plusDays(1));
        comprar(a, "SKU-TEL-002", "10", "20");   // 200
        comprar(a, "SKU-HIL-001", "5", "12");    //  60
        comprar(b, "SKU-TEL-001", "1", "100");   // de otro proveedor

        var h = compraService.historialPorProveedor(a, hoy.minusDays(1), hoy.plusDays(1));
        assertThat(h.proveedor()).isEqualTo("Textiles Bolivia SRL");
        assertThat(h.compras()).hasSize(antes.compras().size() + 2);
        assertThat(h.compras()).allSatisfy(c -> {
            assertThat(c.idProveedor()).isEqualTo(a);
            assertThat(c.detalles()).isNotEmpty();
        });
        assertThat(h.totalBolivianos().subtract(antes.totalBolivianos())).isEqualByComparingTo("260");
    }

    @Test
    void historial_respetaElPeriodo_yRechazaFechasInvertidas() {
        Integer a = proveedor("Textiles Bolivia SRL");
        comprar(a, "SKU-TEL-002", "1", "10");
        var ayer = compraService.historialPorProveedor(a, hoy.minusDays(10), hoy.minusDays(5));
        assertThat(ayer.compras()).isEmpty();
        assertThat(ayer.totalBolivianos()).isEqualByComparingTo("0");
        assertThatThrownBy(() -> compraService.historialPorProveedor(a, hoy, hoy.minusDays(1)))
                .isInstanceOf(ReglaDeNegocioException.class);
        assertThatThrownBy(() -> compraService.historialPorProveedor(-1, hoy, hoy))
                .isInstanceOf(RecursoNoEncontradoException.class);
    }
}
