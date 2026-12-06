package com.creconf.backend;

import com.creconf.backend.dto.*;
import com.creconf.backend.entity.EstadoPedido;
import com.creconf.backend.entity.EtapaProduccion;
import com.creconf.backend.service.DisenoService;
import com.creconf.backend.entity.MoldeLista;
import com.creconf.backend.service.EmpleadoService;
import com.creconf.backend.service.ListaConfirmadaService;
import com.creconf.backend.service.ProduccionService;
import com.creconf.backend.service.PagoService;
import com.creconf.backend.service.PedidoService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Base de las pruebas de integracion contra PostgreSQL real.
 *
 * Requisito: la base creconf_test debe existir (ver README, seccion
 * "Pruebas"). Se corren con:
 *   mvn -pl backend test -Dtest='*IT' -Dsurefire.failIfNoSpecifiedTests=false
 *
 * Levantar el contexto con ddl-auto=validate ya es en si una prueba:
 * si alguna entidad no calza con las tablas, falla aqui.
 */
@SpringBootTest(classes = BackendTestApplication.class)
@ActiveProfiles("it")
@Transactional
public abstract class IntegracionBase {

    @Autowired
    protected JdbcTemplate jdbc;
    @Autowired
    protected PedidoService pedidoService;
    @Autowired
    protected PagoService pagoService;
    @Autowired
    protected DisenoService disenoService;
    @Autowired
    protected ProduccionService produccionService;
    @Autowired
    protected EmpleadoService empleadoService;
    @Autowired
    protected ListaConfirmadaService listaService;

    // Cuentas por area (V11): una sola persona por area.
    protected static final String VENTAS = "ventas@creconf.com";
    protected static final String DISENO = "diseno@creconf.com";
    protected static final String PRODUCCION = "produccion@creconf.com";
    protected static final String ALMACEN = "almacen@creconf.com";
    protected static final String ADMIN = "admin@creconf.com";

    /** Pedido nuevo de N Polera Premium M (130 Bs c/u), cliente Carlos Medina, asesor Ventas. */
    protected PedidoResponse pedidoNuevo(int prendas) {
        return pedidoNuevo("Polera Premium", prendas);
    }

    protected PedidoResponse pedidoNuevo(String producto, int prendas) {
        return pedidoService.registrar(new PedidoRequest(null, idClientePorNombre("Carlos Medina"),
                idEmpleadoPorEmail(VENTAS), "Premium", LocalDate.now().plusDays(20), null,
                List.of(new DetallePedidoRequest(idVariante(producto, "M"), prendas, null, null))));
    }

    protected Integer idUsuarioPorEmail(String email) {
        return jdbc.queryForObject("SELECT id_usuario FROM usuario WHERE email = ?", Integer.class, email);
    }

    protected Integer idInsumo(String sku) {
        return jdbc.queryForObject("SELECT id_insumo FROM insumo WHERE codigo_sku = ?", Integer.class, sku);
    }

    protected BigDecimal existencias(String sku) {
        return jdbc.queryForObject("SELECT existencias_actuales FROM insumo WHERE codigo_sku = ?", BigDecimal.class, sku);
    }

    /** Asigna a Diseño, sube muestra y la aprueba: el pedido queda 'Diseño Aprobado'. */
    protected DisenoResponse disenoAprobado(Integer idPedido) {
        var d = disenoService.asignar(new AsignarDisenoRequest(idPedido, idEmpleadoPorEmail(DISENO)));
        disenoService.iniciarTrabajo(d.idDiseno());
        disenoService.subirMuestra(d.idDiseno(), "https://drive.example/arte.png");
        return disenoService.aprobar(d.idDiseno());
    }

    /** Pedido listo para empezar a cortar: diseño aprobado, lista coordinada y 50% pagado en efectivo. */
    protected PedidoResponse pedidoListoParaCortar(int prendas) {
        return pedidoListoParaCortar("Polera Premium", prendas);
    }

    protected PedidoResponse pedidoListoParaCortar(String producto, int prendas) {
        var p = pedidoNuevo(producto, prendas);
        disenoAprobado(p.idPedido());
        pedidoService.cambiarEstado(p.idPedido(), EstadoPedido.COORDINANDO_LISTA);
        listaConfirmada(p.idPedido());
        BigDecimal mitad = p.totalPedido().divide(BigDecimal.valueOf(2));
        pagoService.registrar(new PagoRequest(p.idPedido(), mitad, "Efectivo", null, null, null));
        return pedidoService.buscarPorId(p.idPedido());
    }

    /** V22: confirma una lista simple (todo Conjunto, Hombre M) que cuadra con las prendas del pedido. */
    protected Listas.Lista listaConfirmada(Integer idPedido) {
        int prendas = pedidoService.buscarPorId(idPedido).prendasAEntregar();
        Integer conjunto = listaService.tiposDePrenda().get(0).idTipoPrenda();
        return listaService.confirmar(new Listas.Confirmar(idPedido, "Dry fit", "Polera Premium", null, null,
                List.of(new Listas.Celda(MoldeLista.HOMBRE, "M", conjunto, prendas)), List.of()),
                null, idUsuarioPorEmail(ADMIN));
    }

    protected Integer idClientePorNombre(String nombre) {
        return jdbc.queryForObject("SELECT id_cliente FROM cliente WHERE nombre = ?", Integer.class, nombre);
    }

    protected Integer idEmpleadoPorEmail(String email) {
        return jdbc.queryForObject("""
                SELECT e.id_empleado FROM empleado e JOIN usuario u ON u.id_usuario = e.id_usuario
                WHERE u.email = ?""", Integer.class, email);
    }

    /**
     * Crea un segundo empleado en un area que ya tiene su cuenta, para las
     * pruebas que necesitan dos personas (reasignar, ranking). Se deshace
     * solo al terminar la prueba. Devuelve el id_empleado.
     */
    protected Integer otroEmpleado(String rol, String area, String nombre, String email) {
        Integer idRol = jdbc.queryForObject("SELECT id_rol FROM rol WHERE nombre = ?", Integer.class, rol);
        String username = email.substring(0, email.indexOf('@'));
        return empleadoService.registrar(new EmpleadoRequest(idRol, username, nombre, null, email,
                "ClavePrueba1", "Indefinido", area)).idEmpleado();
    }

    protected Integer idVariante(String producto, String talla) {
        return jdbc.queryForObject("""
                SELECT v.id_variante FROM variante_producto v JOIN producto p ON p.id_producto = v.id_producto
                WHERE p.nombre = ? AND v.talla = ?""", Integer.class, producto, talla);
    }

    /** Pedido producido completo (5 etapas): queda 'Listo para Despacho' con 50% pagado. */
    protected PedidoResponse pedidoListoParaDespacho(int prendas) {
        var p = pedidoListoParaCortar(prendas);
        Integer produccion = idEmpleadoPorEmail(PRODUCCION);
        for (EtapaProduccion e : EtapaProduccion.values()) {
            var etapa = produccionService.iniciarEtapa(new IniciarEtapaRequest(p.idPedido(), e, produccion, null));
            produccionService.completarEtapa(etapa.idSeguimiento(), null);
        }
        return pedidoService.buscarPorId(p.idPedido());
    }

    /** Registra en efectivo lo que falta pagar. */
    protected void pagarSaldo(Integer idPedido) {
        var p = pedidoService.buscarPorId(idPedido);
        pagoService.registrar(new PagoRequest(idPedido, p.saldoPendiente(), "Efectivo", null, null, null));
    }
}
