package com.creconf.frontend.views.produccion;

import com.creconf.backend.dto.*;
import com.creconf.backend.entity.EstadoPedido;
import com.creconf.backend.entity.EtapaProduccion;
import com.creconf.backend.seguridad.Roles;
import com.creconf.backend.service.EmpleadoService;
import com.creconf.backend.service.InventarioService;
import com.creconf.backend.service.PedidoService;
import com.creconf.backend.service.ProduccionService;
import com.creconf.backend.service.TallerService;
import com.vaadin.flow.component.tabs.TabSheet;
import com.creconf.frontend.seguridad.UsuarioActual;
import com.creconf.frontend.views.Formatos;
import com.creconf.frontend.views.MainLayout;
import com.creconf.frontend.views.ventas.PedidoDetalleView;
import com.creconf.frontend.views.comunes.*;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import jakarta.annotation.security.RolesAllowed;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * CU22 Seguimiento de produccion (Fase 3.6): tablero por areas con entrada y salida de control de calidad,
 * bajadas a ATC y metricas. Lo de abajo es el flujo anterior: tablero de etapas en curso, avance de
 * cada pedido del taller (barra de 5 etapas) e iniciar/completar etapas.
 */
@Route(value = "produccion", layout = MainLayout.class)
@PageTitle("Producción | CRECONF")
@RolesAllowed({Roles.ADMINISTRADOR, Roles.PRODUCCION})
public class ProduccionView extends VerticalLayout {

    /** Fila del taller: el pedido y su avance. */
    private record EnTaller(PedidoResumenResponse pedido, AvanceProduccionResponse avance) {
    }

    private final ProduccionService produccion;
    private final PedidoService pedidos;
    private final EmpleadoService empleados;
    private final InventarioService inventario;
    private final UsuarioActual usuarioActual;
    private final Clock reloj;
    private final Grid<EtapaResponse> enCurso = new Grid<>();
    private final Grid<EnTaller> taller = new Grid<>();
    private final TallerService tallerService;
    private final TabSheet pestanas = new TabSheet();
    private final TableroTaller tablero;

    public ProduccionView(ProduccionService produccion, PedidoService pedidos, EmpleadoService empleados,
                          InventarioService inventario, UsuarioActual usuarioActual, Clock reloj, TallerService tallerService) {
        this.tallerService = tallerService;
        this.produccion = produccion;
        this.pedidos = pedidos;
        this.empleados = empleados;
        this.inventario = inventario;
        this.usuarioActual = usuarioActual;
        this.reloj = reloj;
        setWidthFull();

        enCurso.addComponentColumn(e -> PedidoDetalleView.enlace(e.idPedido(), e.nroHoja())).setHeader("Pedido").setAutoWidth(true).setFlexGrow(0);
        enCurso.addColumn(e -> e.etapa().getValorBd()).setHeader("Etapa").setAutoWidth(true).setFlexGrow(0);
        enCurso.addColumn(EtapaResponse::nombreResponsable).setHeader("Responsable").setFlexGrow(1);
        enCurso.addColumn(e -> Formatos.fechaHora(e.fechaInicio())).setHeader("Inició").setAutoWidth(true).setFlexGrow(0);
        enCurso.addColumn(e -> transcurrido(e.fechaInicio())).setHeader("Lleva").setAutoWidth(true).setFlexGrow(0);
        enCurso.addColumn(EtapaResponse::observaciones).setHeader("Observaciones").setFlexGrow(2);
        enCurso.addComponentColumn(e -> Ui.primario("Completar", VaadinIcon.CHECK, x -> completar(e)))
                .setAutoWidth(true).setFlexGrow(0);
        Ui.lista(enCurso).setAllRowsVisible(true);
        Responsivo.tarjetas(enCurso, e -> new Tarjeta(e.nroHoja() + " · " + e.etapa().getValorBd())
                .subtitulo(e.nombreResponsable())
                .dato("Inició", Formatos.fechaHora(e.fechaInicio()))
                .dato("Lleva", transcurrido(e.fechaInicio()))
                .nota(e.observaciones())
                .pie(Ui.primario("Completar " + e.etapa().getValorBd(), VaadinIcon.CHECK, x -> completar(e))));
        enCurso.setEmptyStateText("No hay etapas en curso.");

        taller.addComponentColumn(t -> PedidoDetalleView.enlace(t.pedido().idPedido(), t.pedido().nroHoja())).setHeader("Pedido").setAutoWidth(true).setFlexGrow(0);
        taller.addColumn(t -> t.pedido().nombreCliente()).setHeader("Cliente").setFlexGrow(1).setWidth("140px");
        taller.addColumn(t -> t.pedido().prendasAEntregar()).setHeader("Prendas").setAutoWidth(true).setFlexGrow(0);
        taller.addComponentColumn(t -> {
            var celda = new VerticalLayout(new Span(Formatos.fecha(t.pedido().fechaEntregaEstimada())));
            celda.setPadding(false);
            celda.setSpacing(false);
            if (t.pedido().atrasado()) {
                celda.add(Estados.plazo(true));
            }
            return celda;
        }).setHeader("Entrega").setAutoWidth(true).setFlexGrow(0);
        taller.addComponentColumn(t -> new AvanceEtapas(t.avance())).setHeader("Avance").setFlexGrow(3).setWidth("340px");
        taller.addComponentColumn(this::accionTaller).setHeader("Siguiente").setAutoWidth(true).setFlexGrow(0);
        Ui.lista(taller).setAllRowsVisible(true);
        Responsivo.tarjetas(taller, t -> new Tarjeta(t.pedido().nroHoja())
                .subtitulo(t.pedido().nombreCliente())
                .etiquetas(t.pedido().atrasado() ? Estados.plazo(true) : null)
                .dato("Prendas", String.valueOf(t.pedido().prendasAEntregar()))
                .dato("Entrega", Formatos.fecha(t.pedido().fechaEntregaEstimada()))
                .extra(new AvanceEtapas(t.avance()))
                .nota(avisoCorte(t))
                .pie(accionTaller(t)));
        taller.setEmptyStateText("No quedan pedidos con el flujo anterior.");

        // Fase 3.6: tablero por areas (flujo editable) + bajadas a ATC + metricas; el flujo de 5 etapas queda
        // solo para los pedidos que empezaron con el
        tablero = new TableroTaller(tallerService, empleados, usuarioActual.idUsuario(), this::materialDelCorte, this::refrescar);
        VerticalLayout anterior = new VerticalLayout(
                Ui.ayuda("Pedidos que empezaron antes del flujo por áreas: terminan con sus 5 etapas "
                        + "(Corte → Impresión → Confección → Plancha → Terminado)."),
                new H3("Etapas en curso"), enCurso, new H3("Pedidos con el flujo anterior"), taller);
        anterior.setPadding(false);
        pestanas.setWidthFull();
        pestanas.add("Tablero por áreas", tablero);
        pestanas.add("Bajadas a ATC", new BajadasAtc(tallerService));
        pestanas.add("Métricas", new MetricasTaller(tallerService, reloj));
        pestanas.add("Flujo anterior", anterior);

        Button flujo = Ui.secundario("Flujo del taller", VaadinIcon.SITEMAP, e -> AreasDialogo.abrir(tallerService, this::refrescar));
        flujo.setVisible(usuarioActual.esAdministrador()); // el flujo lo edita solo el Administrador
        add(Ui.encabezado("Producción", flujo, Ui.secundario("Actualizar", VaadinIcon.REFRESH, e -> refrescar())),
                Ui.ayuda("Control de calidad registra la entrada y la salida de cada pedido en cada área (la hora la pone el "
                        + "sistema). En rojo, los que pasaron la meta de su área. Al terminar, el pedido se baja a Atención al Cliente."),
                pestanas);
        refrescar();
    }

    private void refrescar() {
        long anterior = tablero.refrescar();
        enCurso.setItems(produccion.etapasEnCurso());
        List<EnTaller> filas = new ArrayList<>();
        List<com.creconf.backend.dto.PedidoResumenResponse> enProduccion = pedidos.buscar(EstadoPedido.EN_PRODUCCION, null, false,
                PageRequest.of(0, 200)).getContent();
        // Rendimiento: una sola consulta para saber cuales van por el flujo anterior (antes: una por pedido)
        java.util.Set<Integer> anteriores = tallerService.conFlujoAnterior(
                enProduccion.stream().map(com.creconf.backend.dto.PedidoResumenResponse::idPedido).toList());
        enProduccion.stream().filter(p -> anteriores.contains(p.idPedido()))
                .forEach(p -> filas.add(new EnTaller(p, produccion.avance(p.idPedido()))));
        taller.setItems(filas);
        pestanas.getTabAt(3).setLabel("Flujo anterior (" + Math.max(anterior, filas.size()) + ")");
        pestanas.getTabAt(3).setVisible(anterior > 0 || !filas.isEmpty());
    }

    private Component accionTaller(EnTaller t) {
        AvanceProduccionResponse a = t.avance();
        if (a.etapaEnCurso() != null) {
            return Ui.etiqueta(a.etapaEnCurso().getValorBd() + " en curso", Ui.Tono.ALERTA);
        }
        if (a.siguienteEtapa() == null) {
            return Ui.etiqueta("Terminado", Ui.Tono.EXITO);
        }
        Button iniciar = Ui.secundario("Iniciar " + a.siguienteEtapa().getValorBd(), VaadinIcon.PLAY,
                e -> iniciar(t.pedido(), a.siguienteEtapa()));
        String aviso = avisoCorte(t);
        if (aviso != null) {
            iniciar.setTooltipText(aviso);
        }
        return iniciar;
    }

    /** Si falta pagar para poder cortar (en la PC se ve al pasar el mouse; en el celular, en la tarjeta). */
    private static String avisoCorte(EnTaller t) {
        if (t.avance().etapaEnCurso() != null || t.avance().siguienteEtapa() != EtapaProduccion.CORTE) {
            return null;
        }
        BigDecimal pagado = porcentajePagado(t.pedido());
        return pagado.compareTo(BigDecimal.valueOf(50)) < 0 ? "Pagado " + pagado + "%: el Corte requiere al menos 50%" : null;
    }

    private void iniciar(PedidoResumenResponse p, EtapaProduccion etapa) {
        ComboBox<EmpleadoResponse> responsable = Selectores.empleado(empleados, Selectores.PRODUCCION, "Responsable");
        responsable.setRequiredIndicatorVisible(true);
        responsable.setWidthFull();
        List<EmpleadoResponse> deProduccion = empleados.listarPorArea(Selectores.PRODUCCION);
        deProduccion.stream().filter(x -> x.idUsuario().equals(usuarioActual.idUsuario())).findFirst()
                .or(() -> deProduccion.size() == 1 ? deProduccion.stream().findFirst() : java.util.Optional.empty())
                .ifPresent(responsable::setValue);
        TextArea obs = new TextArea("Observaciones (opcional)");
        obs.setWidthFull();

        VerticalLayout contenido = new VerticalLayout(responsable, obs);
        contenido.setPadding(false);
        if (etapa == EtapaProduccion.CORTE) {
            contenido.addComponentAsFirst(materialDelCorte(p.idPedido()));
        }
        Ui.dialogo("Iniciar " + etapa.getValorBd() + " · " + p.nroHoja(), contenido, "Iniciar etapa", () -> {
            if (responsable.getValue() == null) {
                responsable.setInvalid(true);
                throw Ui.incompleto();
            }
            produccion.iniciarEtapa(new IniciarEtapaRequest(p.idPedido(), etapa, responsable.getValue().idEmpleado(),
                    obs.getValue().isBlank() ? null : obs.getValue().trim()));
            Ui.exito("Etapa «" + etapa.getValorBd() + "» iniciada en " + p.nroHoja());
            refrescar();
        });
    }

    /** Material que se descontara al cortar, segun la ficha tecnica; avisa si falta algo. */
    private Component materialDelCorte(Integer idPedido) {
        List<RequerimientoInsumoResponse> req = inventario.requerimientosDePedido(idPedido);
        if (req.isEmpty()) {
            return Ui.ayuda("Los productos de este pedido no tienen ficha técnica: no se descontará material.");
        }
        Grid<RequerimientoInsumoResponse> g = new Grid<>();
        g.addColumn(RequerimientoInsumoResponse::nombre).setHeader("Insumo").setFlexGrow(1);
        g.addColumn(r -> r.requerido() + " " + r.unidadMedida()).setHeader("Se usará").setAutoWidth(true).setFlexGrow(0);
        g.addColumn(r -> r.disponible() + " " + r.unidadMedida()).setHeader("Hay").setAutoWidth(true).setFlexGrow(0);
        g.addComponentColumn(r -> r.faltante().signum() > 0
                ? Ui.etiqueta("Faltan " + r.faltante(), Ui.Tono.ERROR) : Ui.etiqueta("Alcanza", Ui.Tono.EXITO))
                .setAutoWidth(true).setFlexGrow(0);
        g.setItems(req);
        g.setAllRowsVisible(true);
        Responsivo.tarjetas(g, r -> new Tarjeta(r.nombre())
                .etiquetas(r.faltante().signum() > 0 ? Ui.etiqueta("Faltan " + r.faltante(), Ui.Tono.ERROR) : Ui.etiqueta("Alcanza", Ui.Tono.EXITO))
                .dato("Se usará", r.requerido() + " " + r.unidadMedida())
                .dato("Hay", r.disponible() + " " + r.unidadMedida()));
        VerticalLayout v = new VerticalLayout(new Span("Material que se descontará del inventario:"), g);
        v.setPadding(false);
        return v;
    }

    private void completar(EtapaResponse e) {
        TextArea obs = new TextArea("Observaciones (opcional)");
        obs.setWidthFull();
        Ui.dialogo("Completar " + e.etapa().getValorBd() + " · " + e.nroHoja(), obs, "Completar etapa", () -> {
            EtapaResponse r = produccion.completarEtapa(e.idSeguimiento(), obs.getValue().isBlank() ? null : obs.getValue().trim());
            Ui.exito("Etapa «" + e.etapa().getValorBd() + "» completada" + (r.estadoPedido() == EstadoPedido.LISTO_PARA_DESPACHO
                    ? ": el pedido quedó «Listo para Despacho»" : ""));
            refrescar();
        });
    }

    private static BigDecimal porcentajePagado(PedidoResumenResponse p) {
        if (p.totalPedido() == null || p.totalPedido().signum() == 0) {
            return BigDecimal.ZERO;
        }
        return p.montoAnticipo().multiply(BigDecimal.valueOf(100)).divide(p.totalPedido(), 0, RoundingMode.DOWN);
    }

    private String transcurrido(OffsetDateTime desde) {
        if (desde == null) {
            return "";
        }
        Duration d = Duration.between(desde, OffsetDateTime.now(reloj));
        long horas = d.toHours();
        return horas >= 24 ? (horas / 24) + " d " + (horas % 24) + " h" : horas + " h " + d.toMinutesPart() + " min";
    }
}
