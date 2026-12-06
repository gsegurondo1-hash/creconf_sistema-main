package com.creconf.frontend.views.catalogo;

import com.creconf.backend.dto.Comerciales;
import com.creconf.backend.seguridad.Roles;
import com.creconf.backend.service.ConveniosService;
import com.creconf.frontend.views.Formatos;
import com.creconf.frontend.views.MainLayout;
import com.creconf.frontend.views.comunes.*;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.BigDecimalField;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import jakarta.annotation.security.RolesAllowed;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

/**
 * Alianzas con clubes auspiciados (V20): porcentaje de descuento sobre el total de las proformas de
 * sus clientes (50%, 20%, 5%... segun lo acordado). Las maneja el Administrador; se asignan al
 * cliente desde Clientes y se aplican solas.
 */
@Route(value = "alianzas", layout = MainLayout.class)
@PageTitle("Alianzas | CRECONF")
@RolesAllowed({Roles.ADMINISTRADOR})
public class AlianzasView extends VerticalLayout {

    private final ConveniosService convenios;
    private final Clock reloj;
    private final Grid<Comerciales.Alianza> grid = new Grid<>();

    public AlianzasView(ConveniosService convenios, Clock reloj) {
        this.convenios = convenios;
        this.reloj = reloj;
        setSizeFull();

        grid.addColumn(Comerciales.Alianza::nombre).setHeader("Club / convenio").setFlexGrow(2);
        grid.addColumn(a -> Formatos.porcentaje(a.porcentaje())).setHeader("Descuento").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(a -> Formatos.fecha(a.vigenteDesde()) + " – " + (a.vigenteHasta() == null ? "sin fin" : Formatos.fecha(a.vigenteHasta())))
                .setHeader("Vigencia").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(Comerciales.Alianza::clientes).setHeader("Clientes").setAutoWidth(true).setFlexGrow(0);
        grid.addComponentColumn(AlianzasView::estado).setHeader("Estado").setAutoWidth(true).setFlexGrow(0);
        Ui.anchoAcciones(grid.addComponentColumn(a -> Ui.acciones(acciones(a))).setHeader("Acciones"), 2);
        Ui.lista(grid).setSizeFull();
        grid.setTooltipGenerator(Comerciales.Alianza::observacion);
        Responsivo.tarjetas(grid, a -> new Tarjeta(a.nombre() + " · " + Formatos.porcentaje(a.porcentaje()))
                .etiquetas(estado(a))
                .dato("Clientes", String.valueOf(a.clientes()))
                .nota(a.observacion())
                .acciones(acciones(a)));
        grid.setEmptyStateText("Sin alianzas. Crea la primera con «Nueva alianza».");

        add(Ui.encabezado("Alianzas", Ui.primario("Nueva alianza", VaadinIcon.PLUS, e -> dialogo(null))),
                Ui.ayuda("Asigna la alianza a cada cliente desde Clientes → «Alianza». Su descuento se aplica solo en sus proformas."),
                grid);
        refrescar();
    }

    private static Component estado(Comerciales.Alianza a) {
        return !a.habilitada() ? Ui.etiqueta("Deshabilitada", Ui.Tono.APAGADO)
                : a.vigente() ? Ui.etiqueta("Vigente", Ui.Tono.EXITO) : Ui.etiqueta("Fuera de vigencia", Ui.Tono.APAGADO);
    }

    private List<Accion> acciones(Comerciales.Alianza a) {
        return List.of(
                Accion.de(VaadinIcon.EDIT, "Editar", () -> dialogo(a)),
                a.habilitada()
                        ? Accion.de(VaadinIcon.BAN, "Deshabilitar", () -> {
                            convenios.habilitarAlianza(a.idAlianza(), false);
                            refrescar();
                        }).peligro()
                        : Accion.de(VaadinIcon.CHECK, "Habilitar", () -> {
                            convenios.habilitarAlianza(a.idAlianza(), true);
                            refrescar();
                        }));
    }

    private void dialogo(Comerciales.Alianza existente) {
        TextField nombre = new TextField("Club / convenio");
        BigDecimalField porcentaje = new BigDecimalField("Descuento (%)");
        porcentaje.setHelperText("Sobre el total de la proforma (por ejemplo 50, 20 o 5).");
        DatePicker desde = Ui.fecha("Vigente desde");
        DatePicker hasta = Ui.fecha("Vigente hasta (opcional)");
        TextArea observacion = new TextArea("Observación (opcional)");

        FormularioDto<Comerciales.AlianzaRequest> binder = new FormularioDto<>(Comerciales.AlianzaRequest.class);
        binder.enlazar(nombre, "nombre");
        binder.enlazar(porcentaje, "porcentaje");
        binder.enlazar(desde, "vigenteDesde");
        binder.enlazar(hasta, "vigenteHasta");
        binder.enlazar(observacion, "observacion");
        binder.readRecord(existente == null
                ? new Comerciales.AlianzaRequest("", null, LocalDate.now(reloj), null, null)
                : new Comerciales.AlianzaRequest(existente.nombre(), existente.porcentaje(), existente.vigenteDesde(),
                existente.vigenteHasta(), existente.observacion()));

        FormLayout form = new FormLayout(nombre, porcentaje, desde, hasta, observacion);
        Ui.columnas(form, 2);
        form.setColspan(nombre, 2);
        form.setColspan(observacion, 2);
        Ui.dialogo(existente == null ? "Nueva alianza" : "Editar alianza", form, "Guardar alianza", () -> {
            Comerciales.AlianzaRequest r = binder.writeRecord();
            if (existente == null) {
                convenios.crearAlianza(r);
            } else {
                convenios.actualizarAlianza(existente.idAlianza(), r);
            }
            Ui.exito("Alianza «" + r.nombre() + "» guardada");
            refrescar();
        });
    }

    private void refrescar() {
        grid.setItems(convenios.alianzas());
    }
}
