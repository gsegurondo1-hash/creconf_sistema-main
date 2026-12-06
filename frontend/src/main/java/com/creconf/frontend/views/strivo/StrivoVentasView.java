package com.creconf.frontend.views.strivo;

import com.creconf.backend.dto.ClienteResponse;
import com.creconf.backend.dto.Strivo;
import com.creconf.backend.seguridad.Roles;
import com.creconf.backend.service.ClienteService;
import com.creconf.backend.service.StrivoService;
import com.creconf.frontend.seguridad.UsuarioActual;
import com.creconf.frontend.views.Formatos;
import com.creconf.frontend.views.MainLayout;
import com.creconf.frontend.views.comunes.*;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import jakarta.annotation.security.RolesAllowed;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Venta directa STRIVO (V19): prendas por unidad, talla y color, con pago unico. Ejemplo: 1 polera
 * de la 1ra Exclusiva, rojo, talla L, Bs 160. Vende el Asesor (y el Administrador); anular la
 * venta (devuelve las prendas al stock) es solo del Administrador.
 */
@Route(value = "strivo/ventas", layout = MainLayout.class)
@PageTitle("Ventas STRIVO | CRECONF")
@RolesAllowed({Roles.ADMINISTRADOR, Roles.ASESOR})
public class StrivoVentasView extends VerticalLayout {

    private static final int MAX_MB = 10; // creconf.archivos.max-mb-imagen: luego se comprime

    private final StrivoService strivo;
    private final ClienteService clientes;
    private final UsuarioActual usuarioActual;
    private final Grid<Strivo.Venta> grid = new Grid<>();
    private final DatePicker desde = Ui.fecha("Desde");
    private final DatePicker hasta = Ui.fecha("Hasta");
    private final Span resumen = new Span();

    public StrivoVentasView(StrivoService strivo, ClienteService clientes, UsuarioActual usuarioActual, Clock reloj) {
        this.strivo = strivo;
        this.clientes = clientes;
        this.usuarioActual = usuarioActual;
        setSizeFull();

        LocalDate hoy = LocalDate.now(reloj);
        desde.setValue(hoy.withDayOfMonth(1));
        hasta.setValue(hoy);
        desde.addValueChangeListener(e -> refrescar());
        hasta.addValueChangeListener(e -> refrescar());
        resumen.addClassName("texto-ayuda");

        grid.addColumn(Strivo.Venta::nroVenta).setHeader("Nº venta").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(v -> Formatos.fechaHora(v.fecha())).setHeader("Fecha").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(Strivo.Venta::cliente).setHeader("Cliente").setFlexGrow(1);
        var prendas = grid.addColumn(Strivo.Venta::prendas).setHeader("Prendas").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(v -> Formatos.bs(v.total())).setHeader("Total").setAutoWidth(true).setFlexGrow(0);
        var metodo = grid.addColumn(Strivo.Venta::metodoPago).setHeader("Pago").setAutoWidth(true).setFlexGrow(0);
        var vendedor = grid.addColumn(Strivo.Venta::vendedor).setHeader("Vendió").setFlexGrow(1);
        grid.addComponentColumn(StrivoVentasView::estado).setHeader("Estado").setAutoWidth(true).setFlexGrow(0);
        Ui.anchoAcciones(grid.addComponentColumn(v -> Ui.acciones(acciones(v))).setHeader("Acciones"), 3);
        Responsivo.soloPc(prendas, metodo, vendedor);
        Ui.lista(grid).setSizeFull();
        Responsivo.tarjetas(grid, v -> new Tarjeta(v.nroVenta() + " · " + Formatos.bs(v.total()))
                .subtitulo(Formatos.fechaHora(v.fecha()) + " · " + v.cliente())
                .etiquetas(estado(v))
                .dato("Prendas", String.valueOf(v.prendas()))
                .dato("Pago", v.metodoPago())
                .acciones(acciones(v)));
        grid.setEmptyStateText("No hay ventas STRIVO en estas fechas.");

        add(Ui.encabezado("Ventas STRIVO", Ui.primario("Nueva venta", VaadinIcon.CART, e -> nuevaVenta())),
                Ui.filtros(desde, hasta, resumen), grid);
        refrescar();
    }

    private static Component estado(Strivo.Venta v) {
        return Ui.etiqueta(v.estado(), v.anulada() ? Ui.Tono.APAGADO : Ui.Tono.EXITO);
    }

    private List<Accion> acciones(Strivo.Venta v) {
        List<Accion> a = new ArrayList<>();
        a.add(Accion.de(VaadinIcon.EYE, "Ver detalle", () -> detalle(v)));
        if (v.idArchivoComprobante() != null) {
            a.add(Accion.de(VaadinIcon.PICTURE, "Ver comprobante",
                    () -> VisorImagen.abrir("Comprobante · " + v.nroVenta(), strivo.comprobante(v.idVenta()))));
        }
        if (!v.anulada() && usuarioActual.esAdministrador()) {
            a.add(Accion.de(VaadinIcon.BAN, "Anular venta", () -> anular(v)).peligro());
        }
        return a;
    }

    private void refrescar() {
        if (desde.getValue() == null || hasta.getValue() == null) {
            return;
        }
        List<Strivo.Venta> ventas = strivo.ventas(desde.getValue(), hasta.getValue());
        grid.setItems(ventas);
        List<Strivo.Venta> validas = ventas.stream().filter(v -> !v.anulada()).toList();
        resumen.setText(validas.size() + (validas.size() == 1 ? " venta · " : " ventas · ")
                + validas.stream().mapToInt(Strivo.Venta::prendas).sum() + " prendas · "
                + Formatos.bs(validas.stream().map(Strivo.Venta::total).reduce(BigDecimal.ZERO, BigDecimal::add)));
    }

    // ------------------------------------------------------------------ nueva venta

    /** Una linea del carrito: prenda (talla y color) y cantidad. */
    private record Linea(Strivo.Existencia prenda, int cantidad) {
        BigDecimal subtotal() {
            return prenda.precio().multiply(BigDecimal.valueOf(cantidad));
        }
    }

    private void nuevaVenta() {
        List<Strivo.Existencia> disponibles = strivo.existencias(null, false).stream().filter(e -> e.cantidad() > 0).toList();
        if (disponibles.isEmpty()) {
            Ui.aviso("No hay prendas STRIVO con stock. Almacén las ingresa en «Stock STRIVO».");
            return;
        }
        List<Linea> carrito = new ArrayList<>();

        ComboBox<ClienteResponse> cliente = Selectores.cliente(clientes, "Cliente (opcional)");
        cliente.setHelperText("Déjalo vacío si es una venta de mostrador.");
        ComboBox<Strivo.Existencia> prenda = new ComboBox<>("Prenda");
        prenda.setItems(disponibles);
        prenda.setItemLabelGenerator(e -> e.descripcion() + " · " + Formatos.bs(e.precio()) + " (hay " + e.cantidad() + ")");
        IntegerField cantidad = new IntegerField("Cantidad");
        cantidad.setMin(1);
        cantidad.setValue(1);
        cantidad.setStepButtonsVisible(true);
        cantidad.addClassName("campo-corto");

        Grid<Linea> lineas = new Grid<>();
        Span total = new Span();
        total.addClassName("total-estimado");
        Runnable redibujar = () -> {
            lineas.setItems(carrito);
            lineas.setVisible(!carrito.isEmpty());
            total.setText("Total: " + Formatos.bs(carrito.stream().map(Linea::subtotal).reduce(BigDecimal.ZERO, BigDecimal::add)));
        };
        lineas.addColumn(l -> l.prenda().descripcion()).setHeader("Prenda").setFlexGrow(2);
        lineas.addColumn(Linea::cantidad).setHeader("Cant.").setAutoWidth(true).setFlexGrow(0);
        lineas.addColumn(l -> Formatos.bs(l.prenda().precio())).setHeader("Precio").setAutoWidth(true).setFlexGrow(0);
        lineas.addColumn(l -> Formatos.bs(l.subtotal())).setHeader("Subtotal").setAutoWidth(true).setFlexGrow(0);
        lineas.addComponentColumn(l -> {
            Button quitar = new Button(VaadinIcon.TRASH.create(), e -> {
                carrito.remove(l);
                redibujar.run();
            });
            quitar.addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE, ButtonVariant.LUMO_ERROR);
            quitar.setAriaLabel("Quitar");
            return quitar;
        }).setAutoWidth(true).setFlexGrow(0);
        Ui.lista(lineas).setAllRowsVisible(true);
        Responsivo.tarjetas(lineas, l -> new Tarjeta(l.prenda().descripcion())
                .dato("Cantidad", String.valueOf(l.cantidad()))
                .dato("Subtotal", Formatos.bs(l.subtotal())));

        Button agregar = Ui.secundario("Agregar", VaadinIcon.PLUS, e -> {
            Strivo.Existencia p = prenda.getValue();
            Integer c = cantidad.getValue();
            prenda.setInvalid(p == null);
            if (p == null || c == null || c < 1) {
                return;
            }
            int yaEnCarrito = carrito.stream().filter(l -> l.prenda().idVariante().equals(p.idVariante()))
                    .mapToInt(Linea::cantidad).sum();
            if (yaEnCarrito + c > p.cantidad()) {
                Ui.aviso("Solo hay " + p.cantidad() + " de " + p.descripcion());
                return;
            }
            carrito.removeIf(l -> l.prenda().idVariante().equals(p.idVariante()));
            carrito.add(new Linea(p, yaEnCarrito + c));
            prenda.clear();
            cantidad.setValue(1);
            redibujar.run();
        });
        prenda.addClassName("campo-largo");
        var elegir = Ui.filaCampos(prenda, cantidad, agregar);
        elegir.setAlignItems(com.vaadin.flow.component.orderedlayout.FlexComponent.Alignment.BASELINE);

        Select<String> metodo = new Select<>();
        metodo.setLabel("Método de pago");
        metodo.setItems("Efectivo", "QR");
        metodo.setValue("Efectivo");
        TextField nroQr = new TextField("Nº de comprobante QR");
        TextArea detalle = new TextArea("Detalle (opcional)");
        detalle.setMaxLength(500);
        CampoImagen comprobante = new CampoImagen("Comprobante (imagen, opcional)", MAX_MB);
        Runnable segunMetodo = () -> {
            boolean qr = "QR".equals(metodo.getValue());
            nroQr.setVisible(qr);
            comprobante.setVisible(qr);
        };
        metodo.addValueChangeListener(e -> segunMetodo.run());
        segunMetodo.run();
        redibujar.run();

        FormLayout pago = new FormLayout(metodo, nroQr, detalle, comprobante);
        Ui.columnas(pago, 2);
        pago.setColspan(detalle, 2);
        pago.setColspan(comprobante, 2);

        VerticalLayout contenido = new VerticalLayout(cliente, elegir, lineas, total, pago);
        contenido.setPadding(false);
        Ui.dialogo("Nueva venta STRIVO", contenido, "Registrar venta", () -> {
            if (carrito.isEmpty()) {
                prenda.setInvalid(true);
                prenda.setErrorMessage("Agrega al menos una prenda");
                throw Ui.incompleto();
            }
            Strivo.Venta v = strivo.vender(new Strivo.VentaRequest(
                            cliente.getValue() == null ? null : cliente.getValue().idCliente(), metodo.getValue(),
                            nroQr.getValue(), detalle.getValue(),
                            carrito.stream().map(l -> new Strivo.LineaVenta(l.prenda().idVariante(), l.cantidad())).toList()),
                    comprobante.getValor(), usuarioActual.idEmpleado(), usuarioActual.idUsuario());
            Ui.exito("Venta " + v.nroVenta() + " registrada por " + Formatos.bs(v.total()));
            refrescar();
        }).addClassName("dialogo-ancho");
    }

    private void detalle(Strivo.Venta v) {
        Grid<Strivo.LineaVendida> g = new Grid<>();
        g.addColumn(l -> l.producto() + " · " + l.talla() + " · " + l.color()).setHeader("Prenda").setFlexGrow(2);
        g.addColumn(Strivo.LineaVendida::cantidad).setHeader("Cant.").setAutoWidth(true).setFlexGrow(0);
        g.addColumn(l -> Formatos.bs(l.precioUnitario())).setHeader("Precio").setAutoWidth(true).setFlexGrow(0);
        g.addColumn(l -> Formatos.bs(l.subtotal())).setHeader("Subtotal").setAutoWidth(true).setFlexGrow(0);
        g.setItems(v.lineas());
        Ui.lista(g).setAllRowsVisible(true);
        Responsivo.tarjetas(g, l -> new Tarjeta(l.producto() + " · " + l.talla() + " · " + l.color())
                .dato("Cantidad", String.valueOf(l.cantidad()))
                .dato("Subtotal", Formatos.bs(l.subtotal())));
        VerticalLayout c = new VerticalLayout(Ui.ficha(
                Ui.dato("Fecha", Formatos.fechaHora(v.fecha())),
                Ui.dato("Cliente", v.cliente()),
                Ui.dato("Vendió", v.vendedor()),
                Ui.dato("Pago", v.metodoPago() + (v.nroComprobanteQr() == null ? "" : " · " + v.nroComprobanteQr())),
                Ui.dato("Total", Formatos.bs(v.total())),
                Ui.dato("Estado", estado(v))), g);
        if (v.detalle() != null) {
            c.add(Ui.dato("Detalle", v.detalle()));
        }
        if (v.anulada()) {
            c.add(Ui.caja("Anulada: " + v.motivoAnulacion(), Ui.Tono.ERROR));
        }
        c.setPadding(false);
        Ui.ver("Venta " + v.nroVenta(), c).addClassName("dialogo-ancho");
    }

    private void anular(Strivo.Venta v) {
        TextArea motivo = new TextArea("Motivo de la anulación");
        motivo.setWidthFull();
        motivo.setRequiredIndicatorVisible(true);
        Ui.dialogo("Anular venta " + v.nroVenta(), new VerticalLayout(
                Ui.ayuda("La venta queda «Anulada» y las prendas vuelven al stock. No se puede deshacer."), motivo),
                "Anular venta", () -> {
                    if (motivo.getValue().isBlank()) {
                        motivo.setInvalid(true);
                        throw Ui.incompleto();
                    }
                    strivo.anular(v.idVenta(), motivo.getValue(), usuarioActual.idUsuario());
                    Ui.exito("Venta " + v.nroVenta() + " anulada; las prendas volvieron al stock");
                    refrescar();
                });
    }
}
