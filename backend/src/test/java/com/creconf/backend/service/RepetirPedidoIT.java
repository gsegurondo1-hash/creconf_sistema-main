package com.creconf.backend.service;

import com.creconf.backend.IntegracionBase;
import com.creconf.backend.RelojDePrueba;
import com.creconf.backend.dto.DetallePedidoRequest;
import com.creconf.backend.dto.PedidoRequest;
import com.creconf.backend.entity.EstadoPedido;
import com.creconf.backend.exception.ReglaDeNegocioException;
import org.junit.jupiter.api.Test;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Sexto ciclo, CU31: repetir un pedido anterior. */
class RepetirPedidoIT extends IntegracionBase {

    @Autowired RepetirPedidoService repetir;
    @Autowired RelojDePrueba reloj;
    @PersistenceContext EntityManager em;

    /** Hibernate no ve los UPDATE directos: se vacia su cache para que relea la BD. */
    private void cambiarEnBd(String sql, Object... args) {
        em.flush();
        jdbc.update(sql, args);
        em.clear();
    }

    @Test
    void preparar_proponeFechaA20Dias_yPreciosDeCatalogoDeHoy() {
        var original = pedidoNuevo(10);
        // el catalogo sube despues del pedido original
        cambiarEnBd("UPDATE producto SET precio_base = precio_base + 10 WHERE nombre = 'Polera Premium'");

        var p = repetir.preparar(original.idPedido());
        assertThat(p.fechaEntrega()).isEqualTo(LocalDate.now(reloj).plusDays(20));
        assertThat(p.idCliente()).isEqualTo(original.idCliente());
        assertThat(p.linea()).isEqualTo("Premium");
        assertThat(p.lineas()).hasSize(1);
        var l = p.lineas().get(0);
        assertThat(l.cantidad()).isEqualTo(10);
        assertThat(l.precioAnterior()).isEqualByComparingTo("130");
        assertThat(l.precioVigente()).isEqualByComparingTo("140");
        assertThat(p.total()).isEqualByComparingTo("1400");
        assertThat(p.observaciones()).contains(original.nroHoja());
    }

    @Test
    void repetir_creaUnPedidoNuevoIndependiente_sinPagosNiDiseno() {
        var original = pedidoNuevo(4);
        var nuevo = repetir.repetir(original.idPedido(), null, idEmpleadoPorEmail(VENTAS), idUsuarioPorEmail(VENTAS));

        assertThat(nuevo.idPedido()).isNotEqualTo(original.idPedido());
        assertThat(nuevo.nroHoja()).isNotEqualTo(original.nroHoja());
        assertThat(nuevo.idCliente()).isEqualTo(original.idCliente());
        assertThat(nuevo.linea()).isEqualTo(original.linea());
        assertThat(nuevo.fechaEntregaEstimada()).isEqualTo(LocalDate.now(reloj).plusDays(20));
        assertThat(nuevo.prendasAEntregar()).isEqualTo(4);
        assertThat(nuevo.totalPedido()).isEqualByComparingTo("520");
        assertThat(nuevo.montoAnticipo()).isEqualByComparingTo("0");
        assertThat(nuevo.estadoPedido()).isEqualTo(EstadoPedido.REGISTRADO);
        assertThat(nuevo.observaciones()).contains(original.nroHoja());
        assertThat(nuevo.detalles()).hasSize(1);
        // el original no cambia
        assertThat(pedidoService.buscarPorId(original.idPedido()).totalPedido()).isEqualByComparingTo("520");
    }

    @Test
    void repetir_omiteLasVariantesQueYaNoSeVenden_yFallaSiNoQuedaNinguna() {
        var original = pedidoService.registrar(new PedidoRequest(null, idClientePorNombre("Carlos Medina"),
                idEmpleadoPorEmail(VENTAS), "Premium", LocalDate.now().plusDays(20), null,
                List.of(new DetallePedidoRequest(idVariante("Polera Premium", "M"), 2, null, null),
                        new DetallePedidoRequest(idVariante("Polera Premium", "L"), 3, null, null))));
        cambiarEnBd("UPDATE variante_producto SET habilitado = FALSE WHERE id_variante = ?",
                idVariante("Polera Premium", "L"));

        var p = repetir.preparar(original.idPedido());
        assertThat(p.lineas()).hasSize(1);
        assertThat(p.omitidas()).hasSize(1).first().asString().contains("ya no está disponible");
        var nuevo = repetir.repetir(original.idPedido(), null, idEmpleadoPorEmail(VENTAS), idUsuarioPorEmail(VENTAS));
        assertThat(nuevo.prendasAEntregar()).isEqualTo(2);

        cambiarEnBd("UPDATE variante_producto SET habilitado = FALSE WHERE id_variante = ?",
                idVariante("Polera Premium", "M"));
        assertThatThrownBy(() -> repetir.repetir(original.idPedido(), null, idEmpleadoPorEmail(VENTAS),
                idUsuarioPorEmail(VENTAS)))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("Ninguna prenda");
    }

    @Test
    void repetir_rechazaFechaPasada_yClienteDeshabilitado() {
        var original = pedidoNuevo(1);
        assertThatThrownBy(() -> repetir.repetir(original.idPedido(), LocalDate.now(reloj).minusDays(1),
                idEmpleadoPorEmail(VENTAS), idUsuarioPorEmail(VENTAS)))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("anterior a hoy");
        cambiarEnBd("UPDATE cliente SET habilitado = FALSE WHERE id_cliente = ?", original.idCliente());
        assertThatThrownBy(() -> repetir.repetir(original.idPedido(), null, idEmpleadoPorEmail(VENTAS),
                idUsuarioPorEmail(VENTAS)))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("deshabilitado");
    }
}
