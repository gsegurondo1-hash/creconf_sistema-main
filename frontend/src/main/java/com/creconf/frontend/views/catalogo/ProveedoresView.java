package com.creconf.frontend.views.catalogo;

import com.creconf.backend.dto.CompraResponse;
import com.creconf.backend.dto.DetalleCompraResponse;
import com.creconf.backend.dto.HistorialCompras;
import com.creconf.backend.dto.ProveedorRequest;
import com.creconf.backend.entity.Proveedor;
import com.creconf.backend.seguridad.Roles;
import com.creconf.backend.service.CompraService;
import com.creconf.backend.service.ProveedorService;
import com.creconf.frontend.views.Formatos;
import com.creconf.frontend.views.MainLayout;
import com.creconf.frontend.views.comunes.*;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.data.renderer.ComponentRenderer;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.EmailField;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import jakarta.annotation.security.RolesAllowed;
import org.springframework.data.domain.PageRequest;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

/** CU12 Gestionar proveedores de telas e insumos. */
@Route(value = "proveedores", layout = MainLayout.class)
@PageTitle("Proveedores | CRECONF")
@RolesAllowed({Roles.ADMINISTRADOR, Roles.ALMACEN})
public class ProveedoresView extends VerticalLayout {

    private final ProveedorService proveedores;
    private final CompraService compras;
    private final Clock clock;
    private final Grid<Proveedor> grid = new Grid<>();

    public ProveedoresView(ProveedorService proveedores, CompraService compras, Clock clock) {
        this.proveedores = proveedores;
        this.compras = compras;
        this.clock = clock;
        setSizeFull();

        grid.addColumn(Proveedor::getNombre).setHeader("Proveedor").setFlexGrow(2);
        grid.addColumn(Proveedor::getContacto).setHeader("Contacto").setFlexGrow(1);
        grid.addColumn(Proveedor::getTelefono).setHeader("Teléfono").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(Proveedor::getEmail).setHeader("Correo").setFlexGrow(1);
        Ui.anchoAcciones(grid.addComponentColumn(p -> Ui.acciones(acciones(p))).setHeader("Acciones"), 3);
        Ui.lista(grid).setSizeFull();
        Responsivo.tarjetas(grid, p -> new Tarjeta(p.getNombre())
                .subtitulo(p.getContacto())
                .dato("Teléfono", p.getTelefono())
                .dato("Correo", p.getEmail())
                .acciones(acciones(p)));

        add(Ui.encabezado("Proveedores", Ui.primario("Nuevo proveedor", VaadinIcon.PLUS, e -> abrir(null))), grid);
        refrescar();
    }

    private List<Accion> acciones(Proveedor p) {
        return List.of(
                Accion.de(VaadinIcon.TIME_BACKWARD, "Historial de compras", () -> historial(p)),
                Accion.de(VaadinIcon.EDIT, "Editar", () -> abrir(p)),
                Accion.de(VaadinIcon.BAN, "Deshabilitar", () -> Ui.confirmar("Deshabilitar «" + p.getNombre() + "»",
                        "No se le podrán registrar compras nuevas.", "Deshabilitar", () -> {
                            proveedores.deshabilitar(p.getIdProveedor());
                            Ui.exito("Proveedor deshabilitado");
                            refrescar();
                        })).peligro());
    }

    private void refrescar() {
        grid.setItems(q -> proveedores.listar(PageRequest.of(q.getPage(), q.getPageSize())).stream());
    }

    private void abrir(Proveedor existente) {
        TextField nombre = new TextField("Nombre / razón social");
        TextField contacto = new TextField("Persona de contacto");
        TextField telefono = Teclados.telefono("Teléfono");
        EmailField email = new EmailField("Correo");

        FormularioDto<ProveedorRequest> binder = new FormularioDto<>(ProveedorRequest.class);
        binder.enlazar(nombre, "nombre");
        binder.enlazar(contacto, "contacto");
        binder.enlazar(telefono, "telefono");
        binder.enlazar(email, "email");
        if (existente != null) {
            binder.readRecord(new ProveedorRequest(existente.getNombre(), existente.getContacto(),
                    existente.getTelefono(), existente.getEmail()));
        }

        FormLayout form = new FormLayout(nombre, contacto, telefono, email);
        form.setColspan(nombre, 2);
        Ui.dialogo(existente == null ? "Nuevo proveedor" : "Editar proveedor", form, "Guardar proveedor", () -> {
            ProveedorRequest datos = binder.writeRecord();
            Proveedor p = existente == null ? proveedores.crear(datos) : proveedores.actualizar(existente.getIdProveedor(), datos);
            Ui.exito("Proveedor «" + p.getNombre() + "» guardado");
            refrescar();
        });
    }

    /** CU30 Consultar historial de compras por proveedor (solo lectura). */
    private void historial(Proveedor p) {
        DatePicker desde = Ui.fecha("Desde");
        DatePicker hasta = Ui.fecha("Hasta");
        LocalDate hoy = LocalDate.now(clock);
        desde.setValue(hoy.minusMonths(6));
        hasta.setValue(hoy);
        Div total = new Div();
        total.addClassName("lista-resumen");
        Grid<CompraResponse> g = new Grid<>();
        g.addColumn(c -> Formatos.fechaHora(c.fechaCompra())).setHeader("Fecha").setAutoWidth(true).setFlexGrow(0);
        g.addColumn(c -> c.referenciaFactura() == null ? "—" : c.referenciaFactura()).setHeader("Factura")
                .setAutoWidth(true).setFlexGrow(0);
        g.addColumn(c -> c.detalles().size() + " insumos").setHeader("Detalle").setAutoWidth(true).setFlexGrow(0);
        g.addColumn(c -> Formatos.bs(c.totalEnBolivianos())).setHeader("Total en Bs").setAutoWidth(true).setFlexGrow(0);
        g.setItemDetailsRenderer(new ComponentRenderer<>(c -> {
            Grid<DetalleCompraResponse> d = new Grid<>();
            d.addColumn(x -> x.codigoSku() + " · " + x.nombreInsumo()).setHeader("Insumo").setFlexGrow(2);
            d.addColumn(x -> x.cantidad().stripTrailingZeros().toPlainString() + " " + x.unidadMedida())
                    .setHeader("Cantidad").setAutoWidth(true);
            d.addColumn(x -> x.costoUnitario() + " " + c.moneda()).setHeader("Costo unit.").setAutoWidth(true);
            d.addColumn(x -> x.subtotal() + " " + c.moneda()).setHeader("Subtotal").setAutoWidth(true);
            d.setItems(c.detalles());
            d.setAllRowsVisible(true);
            return d;
        }));
        g.setEmptyStateText("Este proveedor no tiene compras en el periodo.");
        Ui.lista(g);
        g.setAllRowsVisible(false);
        g.setHeight("320px");
        Responsivo.tarjetas(g, c -> new Tarjeta(Formatos.fechaHora(c.fechaCompra()))
                .dato("Factura", c.referenciaFactura())
                .dato("Insumos", c.detalles().stream()
                        .map(x -> x.nombreInsumo() + " (" + x.cantidad().stripTrailingZeros().toPlainString() + " "
                                + x.unidadMedida() + ")")
                        .collect(java.util.stream.Collectors.joining(", ")))
                .dato("Total en Bs", Formatos.bs(c.totalEnBolivianos())));

        Runnable cargar = () -> {
            if (desde.getValue() == null || hasta.getValue() == null) {
                return;
            }
            if (hasta.getValue().isBefore(desde.getValue())) {
                Ui.aviso("La fecha final no puede ser anterior a la inicial");
                return;
            }
            HistorialCompras h = compras.historialPorProveedor(p.getIdProveedor(), desde.getValue(), hasta.getValue());
            g.setItems(h.compras());
            total.removeAll();
            total.add(Ui.etiqueta(h.compras().size() + (h.compras().size() == 1 ? " compra" : " compras"), Ui.Tono.INFO),
                    Ui.etiqueta("Total comprado: " + Formatos.bs(h.totalBolivianos()) + " Bs", Ui.Tono.NEUTRO));
        };
        desde.addValueChangeListener(e -> cargar.run());
        hasta.addValueChangeListener(e -> cargar.run());

        VerticalLayout contenido = new VerticalLayout(Ui.filaCampos(desde, hasta), total, g);
        contenido.setPadding(false);
        Ui.ver("Historial de compras · " + p.getNombre(), contenido).addClassName("dialogo-ancho");
        cargar.run();
    }
}
