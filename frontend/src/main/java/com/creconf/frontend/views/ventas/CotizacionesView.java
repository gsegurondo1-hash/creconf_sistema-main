package com.creconf.frontend.views.ventas;

import com.creconf.backend.dto.ClienteResponse;
import com.creconf.backend.dto.Comerciales;
import com.creconf.backend.dto.CotizacionRequest;
import com.creconf.backend.dto.CotizacionResponse;
import com.creconf.backend.dto.EmpleadoResponse;
import com.creconf.backend.seguridad.Roles;
import com.creconf.backend.service.*;
import com.creconf.frontend.seguridad.UsuarioActual;
import com.creconf.frontend.views.Formatos;
import com.creconf.frontend.views.MainLayout;
import com.creconf.frontend.views.comunes.*;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.combobox.MultiSelectComboBox;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.AnchorTarget;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Pre;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.server.StreamResource;
import jakarta.annotation.security.RolesAllowed;

import java.io.ByteArrayInputStream;
import java.util.List;

/**
 * CU14 Proformas (Fase 3.3b): Personalizado (todo el portafolio, venta cruzada) o STRIVO (prendas
 * STRIVO por unidad). Ajuste por talla en cada linea, promociones vigentes, alianza del cliente
 * (se aplica sola) y PDF para descargar o imprimir.
 */
@Route(value = "cotizaciones", layout = MainLayout.class)
@PageTitle("Proformas | CRECONF")
@RolesAllowed({Roles.ADMINISTRADOR, Roles.ASESOR})
public class CotizacionesView extends VerticalLayout implements BeforeEnterObserver {

    private final ClienteService clientes;
    private final CotizacionService cotizaciones;
    private final ConveniosService convenios;
    private final ProductoService productos;
    private final VarianteProductoService variantes;
    private final EmpleadoService empleados;
    private final UsuarioActual usuarioActual;

    private final ComboBox<ClienteResponse> cliente;
    private final Grid<CotizacionResponse> grid = new Grid<>();

    public CotizacionesView(ClienteService clientes, CotizacionService cotizaciones, ConveniosService convenios,
                            ProductoService productos, VarianteProductoService variantes, EmpleadoService empleados,
                            UsuarioActual usuarioActual) {
        this.clientes = clientes;
        this.cotizaciones = cotizaciones;
        this.convenios = convenios;
        this.productos = productos;
        this.variantes = variantes;
        this.empleados = empleados;
        this.usuarioActual = usuarioActual;
        setSizeFull();

        cliente = Selectores.cliente(clientes, "Cliente");
        cliente.addClassName("filtro-ancho");
        cliente.setClearButtonVisible(true);
        cliente.setPlaceholder("Todos (últimas 100)");
        cliente.addValueChangeListener(e -> refrescar());

        grid.addColumn(CotizacionResponse::nroProforma).setHeader("Nº proforma").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(c -> Formatos.fechaHora(c.fechaEmision())).setHeader("Fecha").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(CotizacionResponse::nombreCliente).setHeader("Cliente").setFlexGrow(2);
        grid.addComponentColumn(CotizacionesView::tipo).setHeader("Tipo").setAutoWidth(true).setFlexGrow(0);
        var asesor = grid.addColumn(CotizacionResponse::nombreAsesor).setHeader("Asesor").setFlexGrow(1);
        grid.addColumn(c -> Formatos.bs(c.total())).setHeader("Total").setAutoWidth(true).setFlexGrow(0);
        Ui.anchoAcciones(grid.addComponentColumn(c -> Ui.acciones(List.of(
                Accion.de(VaadinIcon.EYE, "Ver proforma e imprimir", () -> ver(c))))).setHeader("Acciones"), 1);
        Responsivo.soloPc(asesor);
        Ui.lista(grid).setSizeFull();
        grid.addItemClickListener(e -> ver(e.getItem()));
        Responsivo.tarjetas(grid, c -> new Tarjeta(c.nroProforma() + " · " + Formatos.bs(c.total()))
                .subtitulo(Formatos.fechaHora(c.fechaEmision()) + " · " + c.nombreCliente())
                .etiquetas(tipo(c))
                .dato("Asesor", c.nombreAsesor())
                .botones(List.of(Accion.de(VaadinIcon.EYE, "Ver e imprimir", () -> ver(c)))));
        grid.setEmptyStateText("Sin proformas.");

        add(Ui.encabezado("Proformas", Ui.primario("Nueva proforma", VaadinIcon.PLUS, e -> nuevaProforma())),
                Ui.filtros(cliente, Ui.ayuda("Elige una proforma para verla, descargarla en PDF o imprimirla.")),
                grid);
        refrescar();
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        event.getLocation().getQueryParameters().getSingleParameter("cliente")
                .map(Integer::valueOf).map(clientes::buscarPorId).ifPresent(cliente::setValue);
    }

    private static Component tipo(CotizacionResponse c) {
        return Ui.etiqueta(c.tipo(), "STRIVO".equals(c.tipo()) ? Ui.Tono.INFO : Ui.Tono.NEUTRO);
    }

    private void refrescar() {
        grid.setItems(cliente.getValue() == null ? cotizaciones.recientes(100)
                : cotizaciones.listarPorCliente(cliente.getValue().idCliente()));
    }

    // ------------------------------------------------------------------ nueva proforma

    private void nuevaProforma() {
        ComboBox<ClienteResponse> paraCliente = Selectores.cliente(clientes, "Cliente");
        paraCliente.setWidthFull();
        paraCliente.setRequiredIndicatorVisible(true);
        paraCliente.setValue(cliente.getValue());
        ComboBox<EmpleadoResponse> asesor = selectorAsesor(empleados, usuarioActual);

        Select<String> tipo = new Select<>();
        tipo.setLabel("Tipo de proforma");
        tipo.setItems("Personalizado", "STRIVO");
        tipo.setValue("Personalizado");
        Span ayudaTipo = new Span();
        ayudaTipo.addClassName("texto-ayuda");

        List<Comerciales.Promocion> vigentes = convenios.promocionesVigentes();
        MultiSelectComboBox<Comerciales.Promocion> promos = new MultiSelectComboBox<>("Promociones (vigentes hoy)");
        promos.setItems(vigentes);
        promos.setItemLabelGenerator(p -> p.nombre() + " (" + p.resumen() + ")");
        promos.setPlaceholder(vigentes.isEmpty() ? "No hay promociones vigentes" : "Ninguna");
        promos.setEnabled(!vigentes.isEmpty());
        promos.setWidthFull();

        Div alianza = new Div();
        Runnable mostrarAlianza = () -> {
            alianza.removeAll();
            ClienteResponse c = paraCliente.getValue();
            if (c != null && c.alianza() != null) {
                alianza.add(Ui.caja("Cliente de la alianza «" + c.alianza() + "»: se aplica sola un "
                        + c.porcentajeAlianza().stripTrailingZeros().toPlainString() + "% de descuento sobre el total.", Ui.Tono.INFO));
            }
        };
        paraCliente.addValueChangeListener(e -> mostrarAlianza.run());
        mostrarAlianza.run();

        EditorLineas lineas = new EditorLineas(productos, variantes, false);
        Runnable segunTipo = () -> {
            boolean strivo = "STRIVO".equals(tipo.getValue());
            lineas.soloStrivoPorUnidad(strivo);
            ayudaTipo.setText(strivo ? "Solo prendas STRIVO por unidad, por talla y color; se paga en un solo pago."
                    : "Todo el portafolio: combos, productos a pedido y también prendas STRIVO (venta cruzada).");
        };
        tipo.addValueChangeListener(e -> segunTipo.run());
        segunTipo.run();

        VerticalLayout contenido = new VerticalLayout(Ui.filaCampos(tipo, asesor), ayudaTipo, paraCliente, alianza, lineas, promos);
        contenido.setPadding(false);
        Dialog d = Ui.dialogo("Nueva proforma", contenido, "Generar proforma", () -> {
            paraCliente.setInvalid(paraCliente.getValue() == null);
            asesor.setInvalid(asesor.getValue() == null);
            if (paraCliente.isInvalid() || asesor.isInvalid() || lineas.estaVacio()) {
                if (lineas.estaVacio()) {
                    Ui.aviso("Agrega al menos una línea.");
                }
                throw Ui.incompleto();
            }
            CotizacionResponse c = cotizaciones.cotizar(new CotizacionRequest(
                    paraCliente.getValue().idCliente(), asesor.getValue().idEmpleado(), lineas.lineas(), tipo.getValue(),
                    promos.getSelectedItems().stream().map(Comerciales.Promocion::idPromocion).toList()),
                    usuarioActual.idUsuario());
            Ui.exito("Proforma " + c.nroProforma() + " por " + Formatos.bs(c.total()));
            cliente.setValue(paraCliente.getValue());
            refrescar();
            ver(c);
        });
        d.addClassName("dialogo-muy-ancho");
    }

    // ------------------------------------------------------------------ ver, descargar, imprimir

    private void ver(CotizacionResponse resumen) {
        CotizacionResponse c = cotizaciones.buscarPorId(resumen.idCotizacion());
        VerticalLayout contenido = new VerticalLayout(Ui.ficha(
                Ui.dato("Cliente", c.nombreCliente()),
                Ui.dato("Fecha", Formatos.fechaHora(c.fechaEmision())),
                Ui.dato("Tipo", tipo(c)),
                Ui.dato("Asesor", c.nombreAsesor())));
        contenido.setPadding(false);

        if (c.lineas().isEmpty()) {
            Pre detalle = new Pre(c.detalle());
            detalle.addClassName("detalle-proforma");
            contenido.add(detalle);
        } else {
            Grid<CotizacionResponse.Linea> g = new Grid<>();
            g.addColumn(l -> (l.codigo() == null ? "" : l.codigo() + " · ") + l.producto()).setHeader("Producto").setFlexGrow(3);
            g.addColumn(l -> l.talla() + " · " + l.color()).setHeader("Talla / color").setFlexGrow(1);
            g.addColumn(CotizacionResponse.Linea::cantidad).setHeader("Cant.").setAutoWidth(true).setFlexGrow(0);
            var base = g.addColumn(l -> Formatos.bs(l.precioBase())).setHeader("Base").setAutoWidth(true).setFlexGrow(0);
            g.addColumn(l -> l.ajusteTalla().signum() == 0 ? "—" : (l.ajusteTalla().signum() > 0 ? "+" : "−") + Formatos.bs(l.ajusteTalla().abs()))
                    .setHeader("Ajuste talla").setAutoWidth(true).setFlexGrow(0);
            g.addColumn(l -> Formatos.bs(l.precioUnitario()) + (l.negociado() ? " *" : "")).setHeader("Unitario").setAutoWidth(true).setFlexGrow(0);
            g.addColumn(l -> Formatos.bs(l.subtotal())).setHeader("Subtotal").setAutoWidth(true).setFlexGrow(0);
            Responsivo.soloPc(base);
            g.setItems(c.lineas());
            Ui.lista(g).setAllRowsVisible(true);
            Responsivo.tarjetas(g, l -> new Tarjeta(l.producto())
                    .subtitulo(l.talla() + " · " + l.color())
                    .dato("Cantidad", String.valueOf(l.cantidad()))
                    .dato("Ajuste talla", l.ajusteTalla().signum() == 0 ? null : Formatos.bs(l.ajusteTalla()))
                    .dato("Unitario", Formatos.bs(l.precioUnitario()))
                    .dato("Subtotal", Formatos.bs(l.subtotal())));
            contenido.add(g);
        }

        Div totales = new Div();
        totales.addClassName("ficha");
        totales.add(Ui.dato("Subtotal (" + c.prendas() + " prendas)", Formatos.bs(c.subtotal())));
        c.promociones().forEach(p -> totales.add(Ui.dato("Promoción " + p.nombre() + " (" + p.resumen() + ")", Formatos.bs(p.monto()))));
        if (c.descuentoAlianza().signum() > 0) {
            totales.add(Ui.dato("Alianza " + c.alianza() + " (−" + c.porcentajeAlianza().stripTrailingZeros().toPlainString()
                    + "%)" + (c.alianzaAplicadaPor() == null ? "" : " · aplicó " + c.alianzaAplicadaPor()),
                    "−" + Formatos.bs(c.descuentoAlianza())));
        }
        Span total = new Span("Total: " + Formatos.bs(c.total()));
        total.addClassName("total-estimado");
        contenido.add(totales, total);

        StreamResource pdf = new StreamResource(c.nroProforma() + ".pdf",
                () -> new ByteArrayInputStream(cotizaciones.pdf(c.idCotizacion())));
        pdf.setContentType("application/pdf");
        Anchor descargar = new Anchor(pdf, "Descargar PDF");
        descargar.getElement().setAttribute("download", true);
        descargar.addClassName("boton-enlace");
        Anchor imprimir = new Anchor(pdf, "Abrir para imprimir");
        imprimir.setTarget(AnchorTarget.BLANK);
        imprimir.addClassName("boton-enlace");
        Div enlaces = new Div(descargar, imprimir);
        enlaces.addClassName("acciones-documento");
        contenido.add(enlaces);

        Ui.ver("Proforma " + c.nroProforma(), contenido).addClassName("dialogo-muy-ancho");
    }

    /** Asesor del pedido/proforma: el propio usuario si es asesor; el administrador elige. */
    static ComboBox<EmpleadoResponse> selectorAsesor(EmpleadoService empleados, UsuarioActual usuarioActual) {
        ComboBox<EmpleadoResponse> asesor = Selectores.empleado(empleados, Selectores.VENTAS, "Asesor");
        asesor.setRequiredIndicatorVisible(true);
        List<EmpleadoResponse> deVentas = empleados.listarPorArea(Selectores.VENTAS);
        deVentas.stream()
                .filter(e -> usuarioActual.tieneRol(Roles.ASESOR) && e.idUsuario().equals(usuarioActual.idUsuario()))
                .findFirst()
                .ifPresentOrElse(yo -> {
                    asesor.setValue(yo);
                    asesor.setReadOnly(true);
                }, () -> {
                    if (deVentas.size() == 1) {
                        asesor.setValue(deVentas.get(0));
                    }
                });
        return asesor;
    }
}
