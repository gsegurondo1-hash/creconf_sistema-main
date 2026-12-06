package com.creconf.frontend.views.catalogo;

import com.creconf.backend.dto.ProveedorRequest;
import com.creconf.backend.entity.Proveedor;
import com.creconf.backend.seguridad.Roles;
import com.creconf.backend.service.ProveedorService;
import com.creconf.frontend.views.MainLayout;
import com.creconf.frontend.views.comunes.*;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.EmailField;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import jakarta.annotation.security.RolesAllowed;
import org.springframework.data.domain.PageRequest;

import java.util.List;

/** CU12 Gestionar proveedores de telas e insumos. */
@Route(value = "proveedores", layout = MainLayout.class)
@PageTitle("Proveedores | CRECONF")
@RolesAllowed({Roles.ADMINISTRADOR, Roles.ALMACEN})
public class ProveedoresView extends VerticalLayout {

    private final ProveedorService proveedores;
    private final Grid<Proveedor> grid = new Grid<>();

    public ProveedoresView(ProveedorService proveedores) {
        this.proveedores = proveedores;
        setSizeFull();

        grid.addColumn(Proveedor::getNombre).setHeader("Proveedor").setFlexGrow(2);
        grid.addColumn(Proveedor::getContacto).setHeader("Contacto").setFlexGrow(1);
        grid.addColumn(Proveedor::getTelefono).setHeader("Teléfono").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(Proveedor::getEmail).setHeader("Correo").setFlexGrow(1);
        Ui.anchoAcciones(grid.addComponentColumn(p -> Ui.acciones(acciones(p))).setHeader("Acciones"), 2);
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
}
