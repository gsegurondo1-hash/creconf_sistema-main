package com.creconf.backend.service;

import com.creconf.backend.IntegracionBase;
import com.creconf.backend.dto.*;
import com.creconf.backend.entity.EstadoPago;
import com.creconf.backend.entity.EstadoPedido;
import com.creconf.backend.exception.DuplicadoException;
import com.creconf.backend.exception.ReglaDeNegocioException;
import jakarta.persistence.EntityManager;
import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.*;

class PedidoServiceIT extends IntegracionBase {

    @Autowired EntityManager em;

    private PedidoRequest pedidoDe(List<DetallePedidoRequest> detalles) {
        return new PedidoRequest(null, idClientePorNombre("Carlos Medina"), idEmpleadoPorEmail(VENTAS),
                "Premium", LocalDate.now().plusDays(15), "  prueba  ", detalles,
                "Descuento por volumen (prueba)"); // V28: solo se guarda si alguna linea esta bajo catalogo
    }

    private PedidoResponse pedidoSimple(int prendas) {
        return pedidoService.registrar(pedidoDe(List.of(
                new DetallePedidoRequest(idVariante("Polera Premium", "M"), prendas, null, null))));
    }

    @Test
    void registrar_calculaTotalesDesdeLasLineasYUsaPrecioDeCatalogo() {
        var r = pedidoService.registrar(pedidoDe(List.of(
                new DetallePedidoRequest(idVariante("Polera Premium", "M"), 10, null, null),                 // 10 x 130 catalogo
                new DetallePedidoRequest(idVariante("Short Estándar", "M"), 10, new BigDecimal("55.5"), null) // precio negociado
        )));

        assertThat(r.totalPedido()).isEqualByComparingTo("1855.00");
        assertThat(r.prendasAEntregar()).isEqualTo(20);
        assertThat(r.detalles()).extracting(DetallePedidoResponse::subtotal)
                .usingElementComparator(BigDecimal::compareTo)
                .containsExactly(new BigDecimal("1300.00"), new BigDecimal("555.00"));

        // Columnas que calcula la BD, releidas por Hibernate (@Generated)
        assertThat(r.montoAnticipo()).isEqualByComparingTo("0");
        assertThat(r.saldoPendiente()).isEqualByComparingTo("1855.00");
        assertThat(r.estadoPago()).isEqualTo(EstadoPago.PENDIENTE);
        assertThat(r.estadoPedido()).isEqualTo(EstadoPedido.REGISTRADO);
        assertThat(r.fechaIngreso()).isNotNull();
        assertThat(r.fechaUltimoEstado()).isNotNull();
        assertThat(r.observaciones()).isEqualTo("prueba");
        assertThat(r.atrasado()).isFalse();
    }

    @Test
    void registrar_generaNumeroDeHojaCorrelativo() {
        var a = pedidoSimple(1);
        var b = pedidoSimple(1);
        String prefijo = "PED-" + LocalDate.now().getYear() + "-";
        assertThat(a.nroHoja()).startsWith(prefijo).hasSize(prefijo.length() + 4);
        int na = Integer.parseInt(a.nroHoja().substring(prefijo.length()));
        int nb = Integer.parseInt(b.nroHoja().substring(prefijo.length()));
        assertThat(nb).isEqualTo(na + 1);
    }

    @Test
    void registrar_rechazaNroHojaDuplicado() {
        var req = new PedidoRequest("ped-2026-0001", idClientePorNombre("Carlos Medina"),
                idEmpleadoPorEmail(VENTAS), "Premium", LocalDate.now().plusDays(5), null,
                List.of(new DetallePedidoRequest(idVariante("Polera Premium", "M"), 1, null, null)));
        assertThatThrownBy(() -> pedidoService.registrar(req))
                .isInstanceOf(DuplicadoException.class).hasMessageContaining("PED-2026-0001");
    }

    @Test
    void registrar_guardaPersonalizacionesPorPrenda() {
        var r = pedidoService.registrar(pedidoDe(List.of(new DetallePedidoRequest(
                idVariante("Polera Premium", "L"), 3, null, List.of(
                        new DetallePedidoItemRequest(10, "  MESSI ", null),
                        new DetallePedidoItemRequest(7, "CR7", "manga larga"))))));
        assertThat(r.detalles().get(0).items())
                .extracting(DetallePedidoItemResponse::numeroDorsal, DetallePedidoItemResponse::nombrePersonalizado)
                .containsExactly(tuple(10, "MESSI"), tuple(7, "CR7"));

        // y se pueden volver a leer (carga en lote de items)
        var leido = pedidoService.buscarPorNroHoja(r.nroHoja().toLowerCase());
        assertThat(leido.detalles().get(0).items()).hasSize(2);
    }

    @Test
    void registrar_rechazaMasPersonalizacionesQuePrendasYDorsalRepetido() {
        Integer v = idVariante("Polera Premium", "L");
        assertThatThrownBy(() -> pedidoService.registrar(pedidoDe(List.of(new DetallePedidoRequest(v, 1, null,
                List.of(new DetallePedidoItemRequest(1, null, null), new DetallePedidoItemRequest(2, null, null)))))))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("solo 1 prendas");

        assertThatThrownBy(() -> pedidoService.registrar(pedidoDe(List.of(new DetallePedidoRequest(v, 5, null,
                List.of(new DetallePedidoItemRequest(9, null, null), new DetallePedidoItemRequest(9, null, null)))))))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("dorsal 9");
    }

    @Test
    void registrar_rechazaVarianteRepetida() {
        Integer v = idVariante("Polera Premium", "M");
        assertThatThrownBy(() -> pedidoService.registrar(pedidoDe(List.of(
                new DetallePedidoRequest(v, 2, null, null), new DetallePedidoRequest(v, 3, null, null)))))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("mas de una linea");
    }

    @Test
    void registrar_rechazaEmpleadoQueNoEsAsesor() {
        var req = new PedidoRequest(null, idClientePorNombre("Carlos Medina"), idEmpleadoPorEmail(DISENO),
                "Premium", LocalDate.now().plusDays(5), null,
                List.of(new DetallePedidoRequest(idVariante("Polera Premium", "M"), 1, null, null)));
        assertThatThrownBy(() -> pedidoService.registrar(req))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("Diseño");
    }

    @Test
    void registrar_validaElDtoAunqueLoLlameOtraCapa() {
        var sinDetalles = new PedidoRequest(null, 1, 1, "Premium", LocalDate.now().plusDays(1), null, List.of());
        assertThatThrownBy(() -> pedidoService.registrar(sinDetalles)).isInstanceOf(ConstraintViolationException.class);

        var lineaInvalida = new PedidoRequest(null, 1, 1, "Oro", LocalDate.now().plusDays(1), null,
                List.of(new DetallePedidoRequest(1, 1, null, null)));
        assertThatThrownBy(() -> pedidoService.registrar(lineaInvalida)).isInstanceOf(ConstraintViolationException.class);

        var fechaPasada = new PedidoRequest(null, 1, 1, "Premium", LocalDate.now().minusDays(1), null,
                List.of(new DetallePedidoRequest(1, 1, null, null)));
        assertThatThrownBy(() -> pedidoService.registrar(fechaPasada)).isInstanceOf(ConstraintViolationException.class);
    }

    @Test
    void aMano_deDisenoAprobadoACoordinandoLista() {
        var p = pedidoNuevo(2);
        assertThat(disenoAprobado(p.idPedido()).estadoPedido()).isEqualTo(EstadoPedido.DISENO_APROBADO);
        var r = pedidoService.cambiarEstado(p.idPedido(), EstadoPedido.COORDINANDO_LISTA);
        assertThat(r.estadoPedido()).isEqualTo(EstadoPedido.COORDINANDO_LISTA);
    }

    @Test
    void cambiarEstado_rechazaSaltosYEstadosQueManejaLaBd() {
        var p = pedidoSimple(1);
        assertThatThrownBy(() -> pedidoService.cambiarEstado(p.idPedido(), EstadoPedido.ENTREGADO))
                .isInstanceOf(ReglaDeNegocioException.class)
                .hasMessageContaining("'Registrado' a 'Entregado'");
        // y el mensaje dice como se llega de verdad
        assertThatThrownBy(() -> pedidoService.cambiarEstado(p.idPedido(), EstadoPedido.COORDINANDO_DISENO))
                .isInstanceOf(ReglaDeNegocioException.class)
                .hasMessageContaining("asignando un diseñador");
    }

    @Test
    void cancelar_exigeResolverPagosQrPendientes() {
        var p = pedidoSimple(2);
        var pago = pagoService.registrar(new PagoRequest(p.idPedido(), new BigDecimal("100"), "QR", null, "QR-CANC-1", null));
        assertThatThrownBy(() -> pedidoService.cambiarEstado(p.idPedido(), EstadoPedido.CANCELADO))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("sin revisar");

        pagoService.rechazar(pago.idPago(), idUsuarioPorEmail(ADMIN), "Comprobante no válido");
        assertThat(pedidoService.cambiarEstado(p.idPedido(), EstadoPedido.CANCELADO).estadoPedido())
                .isEqualTo(EstadoPedido.CANCELADO);
    }

    /**
     * Bug corregido en V7 + @DynamicUpdate: antes, un pedido con fecha de
     * entrega vencida no se podia actualizar en absoluto.
     */
    @Test
    void pedidoAtrasado_sigueSiendoEditableYSeMarcaComoAtrasado() {
        var p = pedidoSimple(1);
        jdbc.execute("ALTER TABLE pedido DISABLE TRIGGER trg_validar_fecha_entrega");
        jdbc.update("UPDATE pedido SET fecha_entrega_estimada = CURRENT_DATE - 3 WHERE id_pedido = ?", p.idPedido());
        jdbc.execute("ALTER TABLE pedido ENABLE TRIGGER trg_validar_fecha_entrega");
        em.clear(); // que Hibernate relea la fecha vencida desde la BD

        // V7 por si sola: un UPDATE que repite la misma fecha vencida ya no falla
        jdbc.update("UPDATE pedido SET fecha_entrega_estimada = fecha_entrega_estimada WHERE id_pedido = ?", p.idPedido());

        disenoService.asignar(new AsignarDisenoRequest(p.idPedido(), idEmpleadoPorEmail(DISENO)));
        var r = pedidoService.buscarPorId(p.idPedido());
        assertThat(r.estadoPedido()).isEqualTo(EstadoPedido.COORDINANDO_DISENO);
        assertThat(r.atrasado()).isTrue();

        var reprogramado = pedidoService.reprogramarEntrega(p.idPedido(), LocalDate.now().plusDays(7));
        assertThat(reprogramado.atrasado()).isFalse();
    }

    @Test
    void listados_filtranPorEstadoClienteYAsesor() {
        var p = pedidoSimple(1);
        disenoService.asignar(new AsignarDisenoRequest(p.idPedido(), idEmpleadoPorEmail(DISENO)));

        var porEstado = pedidoService.listarPorEstado(EstadoPedido.COORDINANDO_DISENO, PageRequest.of(0, 50));
        assertThat(porEstado.getContent()).extracting(PedidoResumenResponse::idPedido).contains(p.idPedido());
        assertThat(porEstado.getContent()).allMatch(x -> x.estadoPedido() == EstadoPedido.COORDINANDO_DISENO);

        assertThat(pedidoService.listarPorCliente(p.idCliente(), PageRequest.of(0, 50)).getContent())
                .extracting(PedidoResumenResponse::idPedido).contains(p.idPedido());
        assertThat(pedidoService.listarPorAsesor(p.idAsesor(), PageRequest.of(0, 50)).getContent())
                .allMatch(x -> x.nombreAsesor().equals("Ventas"));
        assertThat(pedidoService.listar(PageRequest.of(0, 5)).getContent().get(0).idPedido())
                .isEqualTo(p.idPedido()); // mas reciente primero
    }

    @Test
    void buscar_combinaEstadoClienteYAtrasados() {
        var p = pedidoSimple(1);
        var pagina = PageRequest.of(0, 100);

        assertThat(pedidoService.buscar(null, null, false, pagina).getContent().get(0).idPedido())
                .isEqualTo(p.idPedido()); // sin filtros: todos, mas reciente primero
        assertThat(pedidoService.buscar(EstadoPedido.REGISTRADO, p.idCliente(), false, pagina).getContent())
                .extracting(PedidoResumenResponse::idPedido).contains(p.idPedido());
        assertThat(pedidoService.buscar(EstadoPedido.EN_PRODUCCION, null, false, pagina).getContent())
                .extracting(PedidoResumenResponse::idPedido).doesNotContain(p.idPedido());
        assertThat(pedidoService.buscar(null, idClientePorNombre("Club Deportivo Oriente"), false, pagina).getContent())
                .extracting(PedidoResumenResponse::idPedido).doesNotContain(p.idPedido());
        assertThat(pedidoService.buscar(null, null, true, pagina).getContent())
                .extracting(PedidoResumenResponse::idPedido).doesNotContain(p.idPedido()); // entrega en 15 dias

        // se vence la fecha: ahora aparece entre los atrasados
        jdbc.execute("ALTER TABLE pedido DISABLE TRIGGER trg_validar_fecha_entrega");
        jdbc.update("UPDATE pedido SET fecha_entrega_estimada = CURRENT_DATE - 2 WHERE id_pedido = ?", p.idPedido());
        jdbc.execute("ALTER TABLE pedido ENABLE TRIGGER trg_validar_fecha_entrega");
        em.clear();
        var atrasados = pedidoService.buscar(null, null, true, pagina).getContent();
        assertThat(atrasados).extracting(PedidoResumenResponse::idPedido).contains(p.idPedido());
        assertThat(atrasados).allMatch(PedidoResumenResponse::atrasado);

        // un pedido cancelado ya no cuenta como atrasado
        pedidoService.cambiarEstado(p.idPedido(), EstadoPedido.CANCELADO);
        assertThat(pedidoService.buscar(null, null, true, pagina).getContent())
                .extracting(PedidoResumenResponse::idPedido).doesNotContain(p.idPedido());
    }
}
