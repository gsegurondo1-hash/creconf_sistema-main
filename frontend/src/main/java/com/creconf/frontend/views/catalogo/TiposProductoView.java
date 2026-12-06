package com.creconf.frontend.views.catalogo;

import com.creconf.backend.dto.TipoProductoRequest;
import com.creconf.backend.entity.DificultadProduccion;
import com.creconf.backend.entity.TipoProducto;
import com.creconf.backend.seguridad.Roles;
import com.creconf.backend.service.TipoProductoService;
import com.creconf.frontend.views.MainLayout;
import com.creconf.frontend.views.comunes.*;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import jakarta.annotation.security.RolesAllowed;

import java.util.List;

/** CU09 Gestionar tipos de producto: tipo de prenda, dificultad y horas estimadas. */
@Route(value = "tipos-producto", layout = MainLayout.class)
@PageTitle("Tipos de producto | CRECONF")
@RolesAllowed({Roles.ADMINISTRADOR})
public class TiposProductoView extends VerticalLayout {

    private final TipoProductoService tipos;
    private final Grid<TipoProducto> grid = new Grid<>();

    public TiposProductoView(TipoProductoService tipos) {
        this.tipos = tipos;
        setSizeFull();

        grid.addColumn(TipoProducto::getNombre).setHeader("Tipo").setFlexGrow(1);
        grid.addColumn(TipoProducto::getDescripcion).setHeader("Descripción").setFlexGrow(2);
        grid.addColumn(t -> t.getDificultadProduccion().name()).setHeader("Dificultad").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(TipoProducto::getTiempoProduccionHoras).setHeader("Tiempo (h)").setAutoWidth(true).setFlexGrow(0);
        Ui.anchoAcciones(grid.addComponentColumn(t -> Ui.acciones(acciones(t))).setHeader("Acciones"), 2);
        Ui.lista(grid).setSizeFull();
        Responsivo.tarjetas(grid, t -> new Tarjeta(t.getNombre())
                .dato("Dificultad", t.getDificultadProduccion().name())
                .dato("Tiempo", t.getTiempoProduccionHoras() + " h")
                .nota(t.getDescripcion())
                .acciones(acciones(t)));

        add(Ui.encabezado("Tipos de producto", Ui.primario("Nuevo tipo", VaadinIcon.PLUS, e -> abrir(null))), grid);
        refrescar();
    }

    private List<Accion> acciones(TipoProducto t) {
        return List.of(
                Accion.de(VaadinIcon.EDIT, "Editar", () -> abrir(t)),
                Accion.de(VaadinIcon.BAN, "Deshabilitar", () -> Ui.confirmar("Deshabilitar «" + t.getNombre() + "»",
                        "El tipo dejará de aparecer al crear productos.", "Deshabilitar", () -> {
                            tipos.deshabilitar(t.getIdTipoProducto());
                            Ui.exito("Tipo deshabilitado");
                            refrescar();
                        })).peligro());
    }

    private void refrescar() {
        grid.setItems(tipos.listarHabilitados());
    }

    private void abrir(TipoProducto existente) {
        TextField nombre = new TextField("Nombre");
        Select<DificultadProduccion> dificultad = new Select<>();
        dificultad.setLabel("Dificultad de producción");
        dificultad.setItems(DificultadProduccion.values());
        dificultad.setItemLabelGenerator(Enum::name);
        IntegerField horas = new IntegerField("Tiempo de producción (horas)");
        horas.setMin(0);
        TextArea descripcion = new TextArea("Descripción");

        FormularioDto<TipoProductoRequest> binder = new FormularioDto<>(TipoProductoRequest.class);
        binder.enlazar(nombre, "nombre");
        binder.enlazar(descripcion, "descripcion");
        binder.enlazar(dificultad, "dificultadProduccion");
        binder.enlazar(horas, "tiempoProduccionHoras");
        binder.readRecord(existente == null ? new TipoProductoRequest("", null, DificultadProduccion.Media, 2)
                : new TipoProductoRequest(existente.getNombre(), existente.getDescripcion(),
                existente.getDificultadProduccion(), existente.getTiempoProduccionHoras()));

        FormLayout form = new FormLayout(nombre, dificultad, horas, descripcion);
        form.setColspan(descripcion, 2);
        Ui.dialogo(existente == null ? "Nuevo tipo de producto" : "Editar tipo de producto", form, "Guardar tipo", () -> {
            TipoProductoRequest datos = binder.writeRecord();
            TipoProducto t = existente == null ? tipos.crear(datos) : tipos.actualizar(existente.getIdTipoProducto(), datos);
            Ui.exito("Tipo «" + t.getNombre() + "» guardado");
            refrescar();
        });
    }
}
