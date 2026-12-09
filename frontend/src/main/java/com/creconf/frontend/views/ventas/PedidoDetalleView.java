package com.creconf.frontend.views.ventas;

import com.creconf.backend.dto.*;
import com.creconf.backend.entity.EstadoConfirmacionPago;
import com.creconf.backend.entity.EstadoPedido;
import com.creconf.backend.seguridad.Roles;
import com.creconf.backend.service.*;
import com.creconf.frontend.seguridad.UsuarioActual;
import com.creconf.frontend.views.Formatos;
import com.creconf.frontend.views.MainLayout;
import com.creconf.frontend.views.comunes.*;
import com.creconf.frontend.views.listas.ListaDialogos;
import com.creconf.frontend.views.listas.ListasView;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.progressbar.ProgressBar;
import com.vaadin.flow.component.tabs.TabSheet;
import com.vaadin.flow.data.renderer.ComponentRenderer;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import jakarta.annotation.security.RolesAllowed;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Detalle de un pedido con pestañas (Resumen, Lineas, Pagos, Diseño,
 * Produccion, Despacho, Facturas) y las acciones que su estado permite.
 */
@Route(value = "pedidos/:id(\\d+)", layout = MainLayout.class)
@PageTitle("Pedido | CRECONF")
// Todo el personal lo puede leer (el Diseñador, Producción y Almacén lo abren desde sus bandejas);
// cobrar, facturar y cambiar el pedido es solo de Ventas (Asesor) y del Administrador.
@RolesAllowed({Roles.ADMINISTRADOR, Roles.ASESOR, Roles.DISENADOR, Roles.PRODUCCION, Roles.ALMACEN, Roles.COORDINADOR_LISTAS})
public class PedidoDetalleView extends VerticalLayout implements BeforeEnterObserver {

    private final PedidoService pedidos;
    private final PagoService pagos;
    private final DisenoService disenos;
    private final ProduccionService produccion;
    private final ReposicionService reposiciones;
    private final DespachoService despachos;
    private final FacturaService facturas;
    private final Clock reloj;
    private final ListaConfirmadaService listas;
    private final TallerService taller;
    private final RepetirPedidoService repetirPedido;

    private final UsuarioActual usuarioActual;
    private final ProductoService productos;
    private final VarianteProductoService variantes;
    private Integer idPedido;
    private String pestanaActual;

    public PedidoDetalleView(PedidoService pedidos, PagoService pagos, DisenoService disenos,
                             ProduccionService produccion, ReposicionService reposiciones,
                             DespachoService despachos, FacturaService facturas, Clock reloj,
                             UsuarioActual usuarioActual, ListaConfirmadaService listas, TallerService taller,
                             ProductoService productos, VarianteProductoService variantes,
                             RepetirPedidoService repetirPedido) {
        this.repetirPedido = repetirPedido;
        this.productos = productos;
        this.variantes = variantes;
        this.taller = taller;
        this.listas = listas;
        this.usuarioActual = usuarioActual;
        this.pedidos = pedidos;
        this.pagos = pagos;
        this.disenos = disenos;
        this.produccion = produccion;
        this.reposiciones = reposiciones;
        this.despachos = despachos;
        this.facturas = facturas;
        this.reloj = reloj;
        setWidthFull();
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        idPedido = event.getRouteParameters().getInteger("id").orElseThrow();
        cargar();
    }

    /** Vuelve a leer el pedido y redibuja todo (despues de cada accion). */
    private void cargar() {
        PedidoResponse p = pedidos.buscarPorId(idPedido);
        removeAll();

        Span estado = Estados.pedido(p.estadoPedido());
        HorizontalLayout etiquetas = new HorizontalLayout(estado);
        if (!p.estadoPedido().esFinal()) {
            etiquetas.add(Estados.plazo(p.atrasado()));
        }
        boolean ventas = esVentas();
        Button volver = Ui.icono(VaadinIcon.ARROW_LEFT, ventas ? "Volver a pedidos" : "Volver",
                e -> getUI().ifPresent(ui -> {
                    if (ventas) {
                        if (p.esProspecto()) {
                            ui.navigate(ProspectosView.class);
                        } else {
                            ui.navigate(PedidosView.class);
                        }
                    } else {
                        ui.getPage().getHistory().back();
                    }
                }));
        var encabezado = Ui.encabezado((p.esProspecto() ? "Prospecto " : "Pedido ") + p.nroHoja(),
                ventas ? accionesDeEstado(p) : new Component[0]);
        encabezado.addComponentAsFirst(volver);
        encabezado.addComponentAtIndex(2, etiquetas);

        Div siguiente = new Div(new Span(siguientePaso(p, veMontos())));
        siguiente.addClassName("siguiente-paso");

        TabSheet pestanas = new TabSheet();
        pestanas.setWidthFull();
        pestanas.add("Resumen", resumen(p));
        pestanas.add("Líneas", lineas(p));
        if (ventas) {
            pestanas.add("Pagos", pagos(p));
        }
        pestanas.add("Diseño", diseno(p));
        pestanas.add("Lista", lista(p));
        pestanas.add("Producción", produccion(p));
        pestanas.add("Despacho", despacho(p));
        if (ventas) {
            pestanas.add("Facturas", facturas(p));
        }
        // al redibujar se queda en la misma pestaña
        if (pestanaActual != null) {
            for (int i = 0, n = ventas ? 8 : 6; i < n; i++) {
                if (pestanas.getTabAt(i).getLabel().equals(pestanaActual)) {
                    pestanas.setSelectedIndex(i);
                }
            }
        }
        pestanas.addSelectedChangeListener(e -> pestanaActual = e.getSelectedTab().getLabel());

        add(encabezado, siguiente, pestanas);
    }

    /** Nº de hoja como enlace al detalle del pedido (lo pueden abrir todos los roles del personal). */
    public static Button enlace(Integer idPedido, String nroHoja) {
        Button b = new Button(nroHoja, e -> e.getSource().getUI().ifPresent(ui -> ui.navigate(PedidoDetalleView.class,
                new com.vaadin.flow.router.RouteParameters("id", String.valueOf(idPedido)))));
        b.addThemeVariants(com.vaadin.flow.component.button.ButtonVariant.LUMO_TERTIARY_INLINE);
        return b;
    }

    /** Cobrar, facturar, cancelar y reprogramar: Ventas (Asesor) y Administrador. */
    private boolean esVentas() {
        return usuarioActual.esAdministrador() || usuarioActual.tieneRol(Roles.ASESOR);
    }

    // ------------------------------------------------------------------ acciones segun el estado

    private Component[] accionesDeEstado(PedidoResponse p) {
        java.util.List<Component> botones = new java.util.ArrayList<>();
        if (p.esProspecto()) {
            // V28: un prospecto se confirma como pedido (con prendas y precios) o se descarta
            if (p.estadoPedido() == EstadoPedido.DISENO_APROBADO) {
                botones.add(Ui.primario("Confirmar pedido", VaadinIcon.CHECK_CIRCLE, e -> ProspectoDialogos.confirmar(
                        pedidos, productos, variantes, usuarioActual, reloj, p, c -> cargar())));
            }
            if (p.estadoPedido() != EstadoPedido.CANCELADO) {
                Button descartar = Ui.secundario("Descartar prospecto", VaadinIcon.CLOSE_CIRCLE,
                        e -> ProspectoDialogos.descartar(pedidos, usuarioActual, p, this::cargar));
                descartar.addThemeVariants(com.vaadin.flow.component.button.ButtonVariant.LUMO_ERROR);
                botones.add(descartar);
            }
            return botones.toArray(Component[]::new);
        }
        botones.add(Ui.secundario("Repetir pedido", VaadinIcon.COPY,
                e -> RepetirPedidoDialogo.abrir(repetirPedido, usuarioActual, reloj, idPedido)));
        if (p.estadoPedido().puedePasarManualmenteA(EstadoPedido.COORDINANDO_LISTA)) {
            botones.add(Ui.primario("Pasar a Coordinando Lista", VaadinIcon.LIST, e -> {
                pedidos.cambiarEstado(idPedido, EstadoPedido.COORDINANDO_LISTA);
                Ui.exito("Pedido en «Coordinando Lista»");
                cargar();
            }));
        }
        if (!p.estadoPedido().esFinal()) {
            botones.add(Ui.secundario("Reprogramar entrega", VaadinIcon.CALENDAR, e -> reprogramar(p)));
        }
        if (p.estadoPedido().puedePasarManualmenteA(EstadoPedido.CANCELADO)) {
            Button cancelar = Ui.secundario("Cancelar pedido", VaadinIcon.CLOSE_CIRCLE, e -> Ui.confirmar(
                    "Cancelar el pedido " + p.nroHoja(),
                    "El pedido quedará «Cancelado» y ya no admitirá cambios ni pagos. Esta acción no se puede deshacer.",
                    "Sí, cancelar pedido", () -> {
                        pedidos.cambiarEstado(idPedido, EstadoPedido.CANCELADO);
                        Ui.exito("Pedido cancelado");
                        cargar();
                    }));
            cancelar.addThemeVariants(com.vaadin.flow.component.button.ButtonVariant.LUMO_ERROR);
            botones.add(cancelar);
        }
        return botones.toArray(Component[]::new);
    }

    private void reprogramar(PedidoResponse p) {
        DatePicker fecha = Ui.fecha("Nueva fecha de entrega");
        fecha.setMin(LocalDate.now(reloj));
        fecha.setValue(p.fechaEntregaEstimada().isBefore(LocalDate.now(reloj)) ? LocalDate.now(reloj).plusDays(7)
                : p.fechaEntregaEstimada());
        fecha.setRequiredIndicatorVisible(true);
        Ui.dialogo("Reprogramar entrega · " + p.nroHoja(), fecha, "Guardar fecha", () -> {
            if (fecha.getValue() == null) {
                fecha.setInvalid(true);
                throw Ui.incompleto();
            }
            pedidos.reprogramarEntrega(idPedido, fecha.getValue());
            Ui.exito("Entrega reprogramada para el " + Formatos.fecha(fecha.getValue()));
            cargar();
        });
    }

    private static String siguientePaso(PedidoResponse p, boolean montos) {
        if (p.esProspecto()) {
            return switch (p.estadoPedido()) {
                case REGISTRADO -> "Prospecto (todavía no es un pedido). Siguiente paso: asignar un diseñador (pestaña Diseño o pantalla Diseño).";
                case COORDINANDO_DISENO -> "Prospecto: el diseñador carga la muestra y el cliente la aprueba.";
                case DISENO_APROBADO -> "El cliente aprobó el diseño: confírmalo como pedido con sus prendas, precios y fecha de entrega («Confirmar pedido»).";
                default -> "Prospecto descartado: ya no admite cambios.";
            };
        }
        return switch (p.estadoPedido()) {
            case REGISTRADO -> "Siguiente paso: asignar un diseñador (pestaña Diseño o pantalla Diseño).";
            case COORDINANDO_DISENO -> "Siguiente paso: el diseñador carga la muestra y el cliente la aprueba.";
            case DISENO_APROBADO -> "Siguiente paso: confirmar la lista de tallas y pasar a «Coordinando Lista».";
            case COORDINANDO_LISTA -> "Siguiente paso: el coordinador confirma la lista (pestaña Lista) y Producción inicia el Corte con al menos el 50% pagado "
                    + (montos ? "(hoy " + p.porcentajePagado().setScale(0, java.math.RoundingMode.HALF_UP) + "%)." : "(lo controla Ventas).");
            case EN_PRODUCCION -> "En producción: el pedido queda listo al completar las 5 etapas.";
            case LISTO_PARA_DESPACHO -> "Siguiente paso: programar la entrega en Despacho. Solo se entrega con saldo 0"
                    + (montos ? " (saldo actual " + Formatos.bs(p.saldoPendiente()) + ")." : ".");
            case ENTREGADO -> "Pedido entregado.";
            case CANCELADO -> "Pedido cancelado: ya no admite cambios.";
        };
    }

    // ------------------------------------------------------------------ pestañas

    /** Montos y pagos: todo el personal menos el Coordinador de listas (V22: no ve pagos). */
    private boolean veMontos() {
        return usuarioActual.esAdministrador() || !usuarioActual.tieneRol(Roles.COORDINADOR_LISTAS);
    }

    private Component resumen(PedidoResponse p) {
        List<Component> datos = new ArrayList<>(List.of(
                Ui.dato("Cliente", p.nombreCliente()),
                Ui.dato("Asesor", p.nombreAsesor()),
                Ui.dato("Línea", p.linea()),
                Ui.dato("Prendas", String.valueOf(p.prendasAEntregar())),
                Ui.dato("Fecha de ingreso", Formatos.fechaHora(p.fechaIngreso())),
                Ui.dato("Entrega estimada", Formatos.fecha(p.fechaEntregaEstimada())),
                Ui.dato("Último cambio de estado", Formatos.fechaHora(p.fechaUltimoEstado()))));
        if (p.nroProspecto() != null && !p.esProspecto()) {
            datos.add(Ui.dato("Prospecto de origen", p.nroProspecto()));
        }
        if (p.esProspecto() && veMontos()) {
            datos.addAll(List.of(
                    Ui.dato("Etapa", "Prospecto: todavía no es un pedido"),
                    Ui.dato("Anticipo de diseño (verificado)", Formatos.bs(p.montoAnticipo()))));
        } else if (veMontos()) {
            if (p.motivoPrecio() != null) {
                datos.add(Ui.dato("Motivo del precio", p.motivoPrecio()));
            }
            ProgressBar pagado = new ProgressBar(0, 100, p.porcentajePagado().min(BigDecimal.valueOf(100)).doubleValue());
            Div barra = new Div(new Span(p.porcentajePagado().setScale(0, java.math.RoundingMode.HALF_UP) + "% pagado"), pagado);
            datos.addAll(List.of(
                    Ui.dato("Estado del pago", Estados.pago(p.estadoPago())),
                    Ui.dato("Total", Formatos.bs(p.totalPedido())),
                    Ui.dato("Pagado (verificado)", Formatos.bs(p.montoAnticipo())),
                    Ui.dato("Saldo pendiente", Formatos.bs(p.saldoPendiente())),
                    Ui.dato("Avance de pago", barra)));
        }
        return new VerticalLayout(Ui.ficha(datos.toArray(Component[]::new)), Ui.dato("Observaciones", p.observaciones()));
    }

    private Component lineas(PedidoResponse p) {
        if (p.esProspecto() && p.detalles().isEmpty()) {
            return new VerticalLayout(Ui.ayuda("Todavía sin prendas: se cargan al confirmar el pedido, cuando el cliente "
                    + "apruebe el diseño."));
        }
        Grid<DetallePedidoResponse> g = new Grid<>();
        g.addColumn(DetallePedidoResponse::nombreProducto).setHeader("Producto").setFlexGrow(2);
        g.addColumn(DetallePedidoResponse::talla).setHeader("Talla").setAutoWidth(true).setFlexGrow(0);
        g.addColumn(DetallePedidoResponse::colorBase).setHeader("Color").setFlexGrow(1);
        g.addColumn(DetallePedidoResponse::cantidad).setHeader("Cantidad").setAutoWidth(true).setFlexGrow(0);
        boolean montos = veMontos();
        g.addColumn(d -> Formatos.bs(d.precioUnitario())).setHeader("Precio unit.").setAutoWidth(true).setFlexGrow(0).setVisible(montos);
        g.addColumn(d -> Formatos.bs(d.subtotal())).setHeader("Subtotal").setAutoWidth(true).setFlexGrow(0).setVisible(montos);
        g.addColumn(d -> d.items() == null || d.items().isEmpty() ? "—" : d.items().size() + " prendas")
                .setHeader("Personalización").setAutoWidth(true).setFlexGrow(0);
        g.setItemDetailsRenderer(new ComponentRenderer<>(d -> {
            if (d.items() == null || d.items().isEmpty()) {
                return Ui.ayuda("Sin personalización.");
            }
            return new Span(d.items().stream()
                    .map(i -> (i.numeroDorsal() == null ? "" : "#" + i.numeroDorsal() + " ")
                            + (i.nombrePersonalizado() == null ? "" : i.nombrePersonalizado())
                            + (i.observacion() == null ? "" : " (" + i.observacion() + ")"))
                    .collect(Collectors.joining(" · ")));
        }));
        g.setItems(p.detalles());
        Ui.lista(g).setAllRowsVisible(true);
        Responsivo.tarjetas(g, d -> new Tarjeta(d.nombreProducto())
                .subtitulo(d.talla() + " · " + d.colorBase())
                .dato("Cantidad", String.valueOf(d.cantidad()))
                .dato("Precio unit.", montos ? Formatos.bs(d.precioUnitario()) : null)
                .dato("Subtotal", montos ? Formatos.bs(d.subtotal()) : null)
                .dato("Personalización", d.items() == null || d.items().isEmpty() ? null : d.items().size() + " prendas"));
        return new VerticalLayout(Ui.ayuda("Elige una línea para ver los dorsales y nombres."), g);
    }

    private Component pagos(PedidoResponse p) {
        Grid<PagoResponse> g = new Grid<>();
        g.addColumn(x -> Formatos.fechaHora(x.fechaPago())).setHeader("Fecha").setAutoWidth(true).setFlexGrow(0);
        g.addColumn(x -> Formatos.bs(x.montoPagado())).setHeader("Monto").setAutoWidth(true).setFlexGrow(0);
        g.addColumn(PagoResponse::metodoPago).setHeader("Método").setAutoWidth(true).setFlexGrow(0);
        g.addColumn(x -> x.tipoPago().getValorBd()).setHeader("Tipo").setFlexGrow(1);
        var pct = g.addColumn(x -> Formatos.porcentaje(x.porcentajeDelTotal()))
                .setHeader("% del total").setAutoWidth(true).setFlexGrow(0);
        var det = g.addColumn(x -> x.detalle() == null ? "" : x.detalle()).setHeader("Detalle").setFlexGrow(1);
        Responsivo.soloPc(pct, det);
        g.addComponentColumn(x -> PagoDialogo.comprobante(pagos, x)).setHeader("Comprobante").setFlexGrow(1);
        g.addComponentColumn(x -> Estados.confirmacion(x.estadoConfirmacion())).setHeader("Estado").setAutoWidth(true).setFlexGrow(0);
        // V28: rastro de cada pago
        var quien = g.addColumn(PedidoDetalleView::quien).setHeader("Registró / verificó").setFlexGrow(1);
        Responsivo.soloPc(quien);
        Ui.anchoAcciones(g.addComponentColumn(x -> Ui.acciones(verificacion(x))).setHeader("Acciones"), 2);
        g.setItems(pagos.listarPorPedido(idPedido));
        Ui.lista(g).setAllRowsVisible(true);
        Responsivo.tarjetas(g, x -> new Tarjeta(Formatos.bs(x.montoPagado()))
                .subtitulo(Formatos.fechaHora(x.fechaPago()))
                .etiquetas(Estados.confirmacion(x.estadoConfirmacion()))
                .dato("Método", x.metodoPago())
                .dato("Tipo", x.tipoPago().getValorBd() + (x.porcentajeDelTotal() == null ? "" : " · " + Formatos.porcentaje(x.porcentajeDelTotal())))
                .dato("Detalle", x.detalle())
                .dato("Comprobante", PagoDialogo.comprobante(pagos, x))
                .dato("Registró / verificó", quien(x))
                .dato("Motivo del rechazo", x.motivoRechazo())
                .botones(verificacion(x)));

        Button registrar = Ui.primario("Registrar pago", VaadinIcon.MONEY, e -> PagoDialogo.abrir(pagos, usuarioActual.idUsuario(), p, x -> cargar()));
        registrar.setEnabled(!p.estadoPedido().esFinal() && (p.esProspecto() || p.saldoPendiente().signum() > 0));
        HorizontalLayout arriba = p.esProspecto()
                ? new HorizontalLayout(Ui.dato("Anticipo de diseño (verificado)", Formatos.bs(p.montoAnticipo())), registrar)
                : new HorizontalLayout(
                        Ui.dato("Total", Formatos.bs(p.totalPedido())),
                        Ui.dato("Pagado (verificado)", Formatos.bs(p.montoAnticipo())),
                        Ui.dato("Saldo", Formatos.bs(p.saldoPendiente())),
                        registrar);
        arriba.setAlignItems(FlexComponent.Alignment.CENTER);
        arriba.addClassName("resumen-montos");
        return new VerticalLayout(arriba, g);
    }

    private Component diseno(PedidoResponse p) {
        return disenos.delPedido(idPedido)
                .<Component>map(d -> new VerticalLayout(botonesDiseno(d), Ui.ficha(
                        Ui.dato("Nº de diseño", d.nroDiseno()),
                        Ui.dato("Estado", Estados.diseno(d.estadoDiseno())),
                        Ui.dato("Diseñador", d.nombreDisenador()),
                        Ui.dato("Asignado", Formatos.fechaHora(d.fechaAsignacion())),
                        Ui.dato("Aprobado", Formatos.fechaHora(d.fechaAprobacion())),
                        Ui.dato("Revisiones del cliente", String.valueOf(d.revisiones())),
                        Ui.dato("Tiempo de respuesta", d.tiempoRespuestaHoras() == null ? null : d.tiempoRespuestaHoras() + " h"),
                        Ui.dato("Muestra", DisenoDialogos.enlaceMuestra(disenos, d))),
                        Ui.dato("Pautas", d.pautasTexto() == null ? (d.imagenesPauta() > 0 ? "Solo imágenes" : "—") : d.pautasTexto()),
                        Ui.dato("Observaciones del cliente", d.observacionesCliente())))
                .orElseGet(() -> new VerticalLayout(Ui.ayuda(p.estadoPedido() == EstadoPedido.CANCELADO
                        ? "El pedido se canceló sin diseño."
                        : "Aún no tiene diseñador asignado. Se asigna desde la pantalla Diseño.")));
    }

    /** Pautas (Ventas las edita mientras no se apruebe; los demas las miran) y muestras del diseño. */
    private Component botonesDiseno(DisenoResponse d) {
        boolean editable = DisenoDialogos.pautasEditables(d, esVentas());
        Button pautas = Ui.secundario(editable ? "Pautas para el diseñador" : "Ver pautas", VaadinIcon.CLIPBOARD_TEXT,
                e -> DisenoDialogos.pautas(disenos, d, editable, usuarioActual.idUsuario(), this::cargar));
        Button muestras = Ui.secundario(d.versionMuestra() > 0 ? "Muestras (" + d.versionMuestra() + ")" : "Muestras",
                VaadinIcon.PICTURE, e -> DisenoDialogos.muestras(disenos, d));
        muestras.setEnabled(d.tieneMuestra());
        HorizontalLayout fila = new HorizontalLayout(pautas, muestras);
        fila.addClassName("fila-envolvente");
        return fila;
    }

    /** Lista confirmada vigente (tallas por molde), hoja de trabajo en PDF e historial de versiones. */
    private Component lista(PedidoResponse p) {
        boolean coordina = usuarioActual.esAdministrador() || usuarioActual.tieneRol(Roles.COORDINADOR_LISTAS);
        return listas.vigente(idPedido)
                .map(l -> {
                    VerticalLayout v = new VerticalLayout();
                    v.setPadding(false);
                    if (coordina) {
                        v.add(Ui.secundario("Corregir en Listas", VaadinIcon.EDIT,
                                e -> getUI().ifPresent(ui -> ui.navigate(ListasView.class))));
                    }
                    v.add(ListaDialogos.pestana(listas, l));
                    return (Component) v;
                })
                .orElseGet(() -> {
                    VerticalLayout v = new VerticalLayout(Ui.ayuda(p.estadoPedido() == EstadoPedido.COORDINANDO_LISTA
                            ? "El coordinador de listas aún no carga la lista confirmada. Sin ella no empieza el Corte."
                            : "La lista confirmada se carga cuando el pedido está en «Coordinando Lista»."));
                    v.setPadding(false);
                    if (coordina && p.estadoPedido() == EstadoPedido.COORDINANDO_LISTA) {
                        v.add(Ui.primario("Cargar lista", VaadinIcon.TABLE, e -> getUI().ifPresent(ui -> ui.navigate(ListasView.class))));
                    }
                    return v;
                });
    }

    private Component produccion(PedidoResponse p) {
        AvanceProduccionResponse a = produccion.avance(idPedido);
        Grid<EtapaResponse> etapas = new Grid<>();
        etapas.addColumn(e -> e.etapa().getValorBd()).setHeader("Etapa").setAutoWidth(true).setFlexGrow(0);
        etapas.addComponentColumn(e -> Estados.etapa(e.estadoEtapa())).setHeader("Estado").setAutoWidth(true).setFlexGrow(0);
        etapas.addColumn(EtapaResponse::nombreResponsable).setHeader("Responsable").setFlexGrow(1);
        etapas.addColumn(e -> Formatos.fechaHora(e.fechaInicio())).setHeader("Inicio").setAutoWidth(true).setFlexGrow(0);
        etapas.addColumn(e -> Formatos.fechaHora(e.fechaFin())).setHeader("Fin").setAutoWidth(true).setFlexGrow(0);
        etapas.addColumn(e -> e.horasReales() == null ? "" : e.horasReales() + " h").setHeader("Horas").setAutoWidth(true).setFlexGrow(0);
        etapas.addColumn(EtapaResponse::observaciones).setHeader("Observaciones").setFlexGrow(2);
        etapas.setItems(a.etapas());
        Ui.lista(etapas).setAllRowsVisible(true);
        Responsivo.tarjetas(etapas, e -> new Tarjeta(e.etapa().getValorBd())
                .subtitulo(e.nombreResponsable())
                .etiquetas(Estados.etapa(e.estadoEtapa()))
                .dato("Inicio", Formatos.fechaHora(e.fechaInicio()))
                .dato("Fin", Formatos.fechaHora(e.fechaFin()))
                .dato("Horas", e.horasReales() == null ? null : e.horasReales() + " h")
                .nota(e.observaciones()));
        etapas.setEmptyStateText("Todavía no inició ninguna etapa.");

        Grid<ReposicionResponse> repos = new Grid<>();
        repos.addColumn(ReposicionResponse::nombreProducto).setHeader("Producto").setFlexGrow(1);
        repos.addColumn(ReposicionResponse::cantidad).setHeader("Cant.").setAutoWidth(true).setFlexGrow(0);
        repos.addColumn(ReposicionResponse::etapaFalla).setHeader("Etapa").setAutoWidth(true).setFlexGrow(0);
        repos.addColumn(ReposicionResponse::detalleFallo).setHeader("Falla").setFlexGrow(2);
        repos.addComponentColumn(r -> Estados.reposicion(r.estado())).setHeader("Estado").setAutoWidth(true).setFlexGrow(0);
        repos.setItems(reposiciones.listarPorPedido(idPedido));
        Ui.lista(repos).setAllRowsVisible(true);
        Responsivo.tarjetas(repos, r -> new Tarjeta(r.nombreProducto())
                .etiquetas(Estados.reposicion(r.estado()))
                .dato("Cantidad", String.valueOf(r.cantidad()))
                .dato("Etapa", r.etapaFalla())
                .nota(r.detalleFallo()));
        repos.setEmptyStateText("Sin reposiciones.");

        if (taller.usaFlujoDeAreas(idPedido)) {
            return new VerticalLayout(recorridoTaller(), new H3("Reposiciones"), repos);
        }
        return new VerticalLayout(
                Ui.ayuda("Este pedido se trabajó con el flujo anterior de 5 etapas."),
                Ui.ficha(Ui.dato("Avance", a.etapasCompletadas() + " de " + a.totalEtapas() + " etapas"),
                        Ui.dato("En curso", a.etapaEnCurso() == null ? "—" : a.etapaEnCurso().getValorBd()),
                        Ui.dato("Siguiente", a.siguienteEtapa() == null ? "—" : a.siguienteEtapa().getValorBd()),
                        Ui.dato("Horas acumuladas", a.horasAcumuladas() + " h")),
                new AvanceEtapas(a), etapas, new H3("Reposiciones"), repos);
    }

    /** Fase 3.6: recorrido del pedido por las areas del taller (entrada, salida, tiempo vs meta) y sus bajadas a ATC. */
    private Component recorridoTaller() {
        List<Taller.Paso> pasos = taller.recorrido(idPedido);
        if (pasos.isEmpty()) {
            return Ui.ayuda("Aún no entró al taller. Control de calidad registra la entrada desde el tablero de Producción.");
        }
        Grid<Taller.Paso> g = new Grid<>();
        g.addColumn(Taller.Paso::area).setHeader("Área").setFlexGrow(1);
        g.addColumn(x -> Formatos.fechaHora(x.entrada())).setHeader("Entró").setAutoWidth(true).setFlexGrow(0);
        g.addColumn(x -> Formatos.fechaHora(x.salida())).setHeader("Salió").setAutoWidth(true).setFlexGrow(0);
        g.addComponentColumn(this::tiempoPaso).setHeader("Tiempo").setAutoWidth(true).setFlexGrow(0);
        var meta = g.addColumn(x -> x.metaHoras() == null ? "—" : Formatos.duracion(x.metaHoras())).setHeader("Meta").setAutoWidth(true).setFlexGrow(0);
        var quien = g.addColumn(x -> (x.registroEntrada() == null ? "" : x.registroEntrada())
                + (x.registroSalida() == null || x.registroSalida().equals(x.registroEntrada()) ? "" : " / " + x.registroSalida()))
                .setHeader("Registró").setFlexGrow(1);
        g.addColumn(x -> x.observacion() == null ? "" : x.observacion()).setHeader("Observación").setFlexGrow(2);
        g.setItems(pasos);
        Ui.lista(g).setAllRowsVisible(true);
        Responsivo.soloPc(meta, quien);
        Responsivo.tarjetas(g, x -> new Tarjeta(x.orden() + ". " + x.area())
                .etiquetas(tiempoPaso(x))
                .dato("Entró", Formatos.fechaHora(x.entrada()))
                .dato("Salió", Formatos.fechaHora(x.salida()))
                .dato("Meta", x.metaHoras() == null ? null : Formatos.duracion(x.metaHoras()))
                .dato("Registró", x.registroEntrada())
                .nota(x.observacion()));

        long hechas = pasos.stream().filter(Taller.Paso::terminado).count();
        Taller.Paso actual = pasos.stream().filter(Taller.Paso::adentro).findFirst().orElse(null);
        VerticalLayout v = new VerticalLayout(Ui.ficha(
                Ui.dato("Avance", hechas + " de " + pasos.size() + " áreas"),
                Ui.dato("Ahora", actual != null ? "En " + actual.area()
                        : hechas == pasos.size() ? "Pasó por todas sus áreas" : "Esperando entrar a la siguiente"),
                Ui.dato("Tiempo en el taller", Formatos.duracion(pasos.stream().map(Taller.Paso::horas)
                        .filter(java.util.Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add)))), g);
        v.setPadding(false);
        List<Taller.Bajada> bajadas = taller.bajadas(idPedido);
        if (!bajadas.isEmpty()) {
            v.add(new H3("Bajadas a Atención al Cliente"));
            for (Taller.Bajada b : bajadas) {
                v.add(Ui.ficha(
                        Ui.dato("Salida", Formatos.fechaHora(b.fecha())),
                        Ui.dato("Verificación", b.completo() ? Ui.etiqueta("Completo · bajó", Ui.Tono.EXITO)
                                : Ui.etiqueta("Incompleto · no bajó", Ui.Tono.ALERTA)),
                        Ui.dato("Prendas", (b.prendasContadas() == null ? "—" : b.prendasContadas()) + " de " + b.prendasPedido()),
                        Ui.dato("Entregó", b.entrega()),
                        Ui.dato("Recibió", b.recibe()),
                        Ui.dato("Observación", b.observacion())));
            }
        }
        return v;
    }

    private Component tiempoPaso(Taller.Paso x) {
        if (x.horas() == null) {
            return Ui.etiqueta("Pendiente", Ui.Tono.APAGADO);
        }
        String t = Formatos.duracion(x.horas()) + (x.adentro() ? " (en curso)" : "");
        return Ui.etiqueta(t, x.demorado() ? Ui.Tono.ERROR : x.adentro() ? Ui.Tono.INFO : Ui.Tono.NEUTRO);
    }

    private Component despacho(PedidoResponse p) {
        return despachos.delPedido(idPedido)
                .<Component>map(d -> {
                    List<Component> datos = new ArrayList<>(List.of(
                            Ui.dato("Estado", Estados.despacho(d.estadoDespacho())),
                            Ui.dato("Tipo de entrega", d.tipoEntrega().getValorBd()),
                            Ui.dato("Fecha programada", Formatos.fechaHora(d.fechaProgramada())),
                            Ui.dato("Semana", d.diaSemana() + " · " + d.semanaAgenda()),
                            Ui.dato("Ciudad", d.ciudadDestino()),
                            Ui.dato("Dirección", d.direccionDestino())));
                    // lo de la Fase 3.8 solo si aplica (sin filas vacias)
                    java.util.function.BiConsumer<String, String> si = (etiqueta, valor) -> {
                        if (valor != null) {
                            datos.add(Ui.dato(etiqueta, valor));
                        }
                    };
                    si.accept("Transporte", d.empresaTransporte());
                    si.accept("Nº de guía", d.nroGuia());
                    si.accept("Repartidor", d.repartidor());
                    si.accept("Salió", d.fechaSalida() == null ? null : Formatos.fechaHora(d.fechaSalida()));
                    si.accept("Tiempo en ruta", d.minutosEnRuta() == null ? null : Formatos.duracionMinutos(d.minutosEnRuta()));
                    si.accept("Entregado", d.fechaEntregado() == null ? null : Formatos.fechaHora(d.fechaEntregado()));
                    si.accept("Recibió", d.recibidoPor() == null ? null
                            : d.recibidoPor() + (d.documentoRecibe() == null ? "" : " · " + d.documentoRecibe()));
                    si.accept("Constancia", d.nroConstancia());
                    datos.add(Ui.dato("Registrado por", d.registradoPor()));
                    VerticalLayout v = new VerticalLayout(Ui.ficha(datos.toArray(Component[]::new)),
                            Ui.dato("Observaciones", d.observacionesFinales()));
                    if (d.nroConstancia() != null) {
                        v.add(com.creconf.frontend.views.despacho.ConstanciaDialogo.enlaces(despachos, d));
                    }
                    return v;
                })
                .orElseGet(() -> new VerticalLayout(Ui.ayuda(p.estadoPedido() == EstadoPedido.LISTO_PARA_DESPACHO
                        ? "Listo para despachar: programa la entrega en la pantalla Despacho."
                        : "La entrega se programa cuando el pedido esté «Listo para Despacho».")));
    }

    private Component facturas(PedidoResponse p) {
        Grid<FacturaResponse> g = new Grid<>();
        g.addColumn(FacturaResponse::nroFactura).setHeader("Nº factura").setAutoWidth(true).setFlexGrow(0);
        g.addColumn(f -> Formatos.fechaHora(f.fechaEmision())).setHeader("Emisión").setAutoWidth(true).setFlexGrow(0);
        g.addColumn(FacturaResponse::nitRazonSocial).setHeader("NIT / razón social").setFlexGrow(2);
        g.addColumn(f -> Formatos.bs(f.montoTotal())).setHeader("Monto").setAutoWidth(true).setFlexGrow(0);
        g.addComponentColumn(f -> Estados.factura(f.estado())).setHeader("Estado").setAutoWidth(true).setFlexGrow(0);
        g.addColumn(FacturaResponse::motivoAnulacion).setHeader("Motivo de anulación").setFlexGrow(1);
        Ui.anchoAcciones(g.addComponentColumn(f -> Ui.acciones(accionesFactura(f))), 2);
        var lista = facturas.listarPorPedido(idPedido);
        g.setItems(lista);
        Ui.lista(g).setAllRowsVisible(true);
        Responsivo.tarjetas(g, f -> new Tarjeta(f.nroFactura())
                .subtitulo(f.nitRazonSocial())
                .etiquetas(Estados.factura(f.estado()))
                .dato("Emisión", Formatos.fechaHora(f.fechaEmision()))
                .dato("Monto", Formatos.bs(f.montoTotal()))
                .nota(f.motivoAnulacion() == null ? null : "Motivo de anulación: " + f.motivoAnulacion())
                .acciones(accionesFactura(f)));
        g.setEmptyStateText("Sin facturas. Se factura un pedido pagado en su totalidad.");

        Button emitir = Ui.primario("Emitir factura", VaadinIcon.FILE_ADD, e -> FacturaDialogos.emitir(facturas,
                new PedidoResumenResponse(p.idPedido(), p.nroHoja(), p.idCliente(), p.nombreCliente(), p.idAsesor(),
                        p.nombreAsesor(), p.linea(), p.fechaIngreso(), p.fechaEntregaEstimada(), p.totalPedido(),
                        p.montoAnticipo(), p.saldoPendiente(), p.estadoPago(), p.estadoPedido(), p.prendasAEntregar(),
                        p.atrasado(), p.confirmado()), java.util.List.of(), this::cargar));
        boolean yaEmitida = lista.stream().anyMatch(f -> f.estado() == com.creconf.backend.entity.EstadoFactura.EMITIDA);
        emitir.setEnabled(p.estadoPago() == com.creconf.backend.entity.EstadoPago.PAGADO_TOTAL
                && p.estadoPedido() != EstadoPedido.CANCELADO && !yaEmitida);
        emitir.setTooltipText(yaEmitida ? "Ya tiene una factura emitida (anúlala para emitir otra)"
                : p.saldoPendiente().signum() > 0 ? "Se factura cuando el pedido esté pagado en su totalidad" : null);
        return new VerticalLayout(emitir, g);
    }

    // ------------------------------------------------------------------ piezas de las pestañas

    /** Verificar o rechazar, solo para pagos QR pendientes. */
    private List<Accion> verificacion(PagoResponse x) {
        return x.estadoConfirmacion() != EstadoConfirmacionPago.PENDIENTE ? List.of()
                : PagosPorVerificarView.verificacion(pagos, usuarioActual.idUsuario(), x, this::cargar);
    }

    /** "Ana" o "Ana · verificó Luis" (V28). */
    private static String quien(PagoResponse x) {
        if (x.registradoPor() == null) {
            return x.verificadoPor() == null ? "—" : "verificó " + x.verificadoPor();
        }
        return x.verificadoPor() == null || x.verificadoPor().equals(x.registradoPor()) ? x.registradoPor()
                : x.registradoPor() + " · verificó " + x.verificadoPor();
    }

    private List<Accion> accionesFactura(FacturaResponse f) {
        Accion ver = Accion.de(VaadinIcon.PRINT, "Ver e imprimir", () -> FacturaDialogos.ver(f));
        return f.estado() == com.creconf.backend.entity.EstadoFactura.EMITIDA
                ? List.of(ver, Accion.de(VaadinIcon.BAN, "Anular", () -> FacturaDialogos.anular(facturas, f, this::cargar)).peligro())
                : List.of(ver);
    }
}
