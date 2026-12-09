package com.creconf.backend.service;

import com.creconf.backend.IntegracionBase;
import com.creconf.backend.config.TiempoConfig;
import com.creconf.backend.dto.ReportesDto.MejorCliente;
import com.creconf.backend.exception.ReglaDeNegocioException;
import com.creconf.backend.entity.EstadoPedido;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Sexto ciclo, CU33: reporte de mejores clientes. */
class MejoresClientesIT extends IntegracionBase {

    @Autowired ReporteService reportes;

    private final LocalDate hoy = LocalDate.now(TiempoConfig.ZONA_BOLIVIA);

    private MejorCliente de(List<MejorCliente> l, String cliente) {
        return l.stream().filter(c -> c.cliente().equals(cliente)).findFirst().orElseThrow();
    }

    @Test
    void ranking_sumaLosPedidosConfirmadosDelClienteYOrdenaPorMonto() {
        var antes = reportes.mejoresClientes(hoy.minusDays(1), hoy.plusDays(1), 500);
        BigDecimalHolder base = new BigDecimalHolder(antes.stream().filter(c -> c.cliente().equals("Carlos Medina"))
                .findFirst().map(MejorCliente::totalComprado).orElse(java.math.BigDecimal.ZERO));
        pedidoNuevo(10);   // 1300
        pedidoNuevo(2);    //  260

        var l = reportes.mejoresClientes(hoy.minusDays(1), hoy.plusDays(1), 500);
        assertThat(de(l, "Carlos Medina").totalComprado().subtract(base.valor)).isEqualByComparingTo("1560");
        assertThat(l).isSortedAccordingTo((a, b) -> b.totalComprado().compareTo(a.totalComprado()));
        assertThat(de(l, "Carlos Medina").ultimoPedido()).isEqualTo(hoy);
    }

    @Test
    void ranking_ignoraPedidosCancelados_yRespetaElLimiteYElPeriodo() {
        var cancelado = pedidoNuevo(100);
        pedidoService.cambiarEstado(cancelado.idPedido(), EstadoPedido.CANCELADO);
        var l = reportes.mejoresClientes(hoy.minusDays(1), hoy.plusDays(1), 500);
        assertThat(l.stream().filter(c -> c.cliente().equals("Carlos Medina"))
                .allMatch(c -> c.totalComprado().compareTo(new java.math.BigDecimal("13000")) < 0)).isTrue();

        assertThat(reportes.mejoresClientes(hoy.minusDays(1), hoy.plusDays(1), 1)).hasSizeLessThanOrEqualTo(1);
        assertThat(reportes.mejoresClientes(hoy.minusDays(30), hoy.minusDays(10), 10)).isEmpty();
        assertThatThrownBy(() -> reportes.mejoresClientes(hoy, hoy.minusDays(1), 10))
                .isInstanceOf(ReglaDeNegocioException.class);
    }

    private record BigDecimalHolder(java.math.BigDecimal valor) {
    }
}
