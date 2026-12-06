package com.creconf.frontend.views.strivo;

import com.creconf.backend.dto.Strivo;
import com.creconf.backend.seguridad.Roles;
import com.creconf.backend.service.StrivoService;
import com.creconf.frontend.seguridad.UsuarioActual;
import com.creconf.frontend.views.Formatos;
import com.creconf.frontend.views.MainLayout;
import com.creconf.frontend.views.comunes.*;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import jakarta.annotation.security.RolesAllowed;

import java.util.ArrayList;
import java.util.List;

/**
 * Stock STRIVO por talla y color (V19). Almacen y el Administrador ingresan, retiran y fijan el
 * minimo; el Asesor solo consulta (para saber que hay al vender). El stock lo mueve la BD.
 */
@Route(value = "strivo/stock", layout = MainLayout.class)
@PageTitle("Stock STRIVO | CRECONF")
@RolesAllowed({Roles.ADMINISTRADOR, Roles.ALMACEN, Roles.ASESOR})
public class StrivoStockView extends VerticalLayout {

    private final StrivoService strivo;
    private final UsuarioActual usuarioActual;
    private final Grid<Strivo.Existencia> grid = new Grid<>();
    private final TextField buscar = Ui.busqueda("Buscar prenda, colección, talla o color…", this::refrescar);
    private final Checkbox soloBajos = new Checkbox("Solo bajo el mínimo");

    public StrivoStockView(StrivoService strivo, UsuarioActual usuarioActual) {
        this.strivo = strivo;
        this.usuarioActual = usuarioActual;
        setSizeFull();
        soloBajos.addValueChangeListener(e -> refrescar());

        grid.addColumn(Strivo.Existencia::producto).setHeader("Prenda").setFlexGrow(2);
        var coleccion = grid.addColumn(e -> e.coleccion() == null ? "" : e.coleccion()).setHeader("Colección").setFlexGrow(1);
        grid.addColumn(Strivo.Existencia::talla).setHeader("Talla").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(Strivo.Existencia::color).setHeader("Color").setFlexGrow(1);
        var precio = grid.addColumn(e -> Formatos.bs(e.precio())).setHeader("Precio").setAutoWidth(true).setFlexGrow(0);
        grid.addComponentColumn(StrivoStockView::semaforo).setHeader("Stock").setAutoWidth(true).setFlexGrow(0);
        var minimo = grid.addColumn(Strivo.Existencia::stockMinimo).setHeader("Mínimo").setAutoWidth(true).setFlexGrow(0);
        Ui.anchoAcciones(grid.addComponentColumn(e -> Ui.acciones(acciones(e))).setHeader("Acciones"), maneja() ? 4 : 1);
        Responsivo.soloPc(coleccion, precio, minimo);
        Ui.lista(grid).setSizeFull();
        Responsivo.tarjetas(grid, e -> new Tarjeta(e.producto())
                .subtitulo(e.talla() + " · " + e.color() + (e.coleccion() == null ? "" : " · " + e.coleccion()))
                .etiquetas(semaforo(e))
                .dato("Precio", Formatos.bs(e.precio()))
                .dato("Mínimo", String.valueOf(e.stockMinimo()))
                .acciones(acciones(e)));
        grid.setEmptyStateText("No hay prendas STRIVO por unidad. Créalas en Catálogo → Productos (marca STRIVO, «Por unidad»).");

        add(Ui.encabezado("Stock STRIVO", Ui.secundario("Actualizar", VaadinIcon.REFRESH, e -> refrescar())),
                Ui.filtros(buscar, soloBajos),
                Ui.ayuda(maneja() ? "El stock cambia solo con ingresos, salidas y ventas: así queda el historial de cada prenda."
                        : "Consulta qué hay disponible antes de vender."),
                grid);
        refrescar();
    }

    /** Ingresar, retirar y fijar el minimo: Almacen y Administrador. */
    private boolean maneja() {
        return usuarioActual.esAdministrador() || usuarioActual.tieneRol(Roles.ALMACEN);
    }

    private static Component semaforo(Strivo.Existencia e) {
        Ui.Tono tono = e.cantidad() == 0 ? Ui.Tono.ERROR : e.bajo() ? Ui.Tono.ALERTA : Ui.Tono.EXITO;
        return Ui.semaforo(e.cantidad() + (e.cantidad() == 1 ? " prenda" : " prendas"), tono);
    }

    private List<Accion> acciones(Strivo.Existencia e) {
        List<Accion> a = new ArrayList<>();
        if (maneja()) {
            a.add(Accion.de(VaadinIcon.PLUS_CIRCLE, "Ingresar prendas", () -> mover(e, true)).exito());
            a.add(Accion.de(VaadinIcon.MINUS_CIRCLE, "Retirar (muestra, merma…)", () -> mover(e, false)));
            a.add(Accion.de(VaadinIcon.ALARM, "Stock mínimo", () -> minimo(e)));
        }
        a.add(Accion.de(VaadinIcon.LIST, "Ver movimientos", () -> movimientos(e)));
        return a;
    }

    private void mover(Strivo.Existencia e, boolean entrada) {
        IntegerField cantidad = new IntegerField("Cantidad");
        cantidad.setMin(1);
        cantidad.setValue(1);
        cantidad.setStepButtonsVisible(true);
        TextField motivo = new TextField(entrada ? "Motivo (opcional)" : "Motivo");
        motivo.setPlaceholder(entrada ? "Llegaron del taller…" : "Muestra para el showroom, merma…");
        motivo.setRequiredIndicatorVisible(!entrada);
        FormLayout form = new FormLayout(cantidad, motivo);
        Ui.dialogo((entrada ? "Ingresar · " : "Retirar · ") + e.descripcion(),
                new VerticalLayout(Ui.ayuda("Hay " + e.cantidad() + " en stock."), form),
                entrada ? "Ingresar" : "Retirar", () -> {
                    if (cantidad.getValue() == null || cantidad.getValue() < 1) {
                        cantidad.setInvalid(true);
                        throw Ui.incompleto();
                    }
                    if (entrada) {
                        strivo.ingresar(e.idVariante(), cantidad.getValue(), motivo.getValue(), usuarioActual.idUsuario());
                    } else {
                        strivo.retirar(e.idVariante(), cantidad.getValue(), motivo.getValue(), usuarioActual.idUsuario());
                    }
                    Ui.exito((entrada ? "Ingresaron " : "Salieron ") + cantidad.getValue() + " · " + e.descripcion());
                    refrescar();
                });
    }

    private void minimo(Strivo.Existencia e) {
        IntegerField minimo = new IntegerField("Stock mínimo");
        minimo.setMin(0);
        minimo.setValue(e.stockMinimo());
        minimo.setStepButtonsVisible(true);
        minimo.setHelperText("Por debajo de este número la prenda se marca para reponer.");
        Ui.dialogo("Stock mínimo · " + e.descripcion(), minimo, "Guardar", () -> {
            strivo.fijarMinimo(e.idVariante(), minimo.getValue() == null ? 0 : minimo.getValue());
            Ui.exito("Mínimo guardado");
            refrescar();
        }).addClassName("dialogo-angosto");
    }

    private void movimientos(Strivo.Existencia e) {
        Grid<Strivo.Movimiento> g = new Grid<>();
        g.addColumn(m -> Formatos.fechaHora(m.fecha())).setHeader("Fecha").setAutoWidth(true).setFlexGrow(0);
        g.addComponentColumn(m -> Ui.etiqueta(m.tipo(), "Entrada".equals(m.tipo()) ? Ui.Tono.EXITO : Ui.Tono.NEUTRO))
                .setHeader("Tipo").setAutoWidth(true).setFlexGrow(0);
        g.addColumn(Strivo.Movimiento::cantidad).setHeader("Cant.").setAutoWidth(true).setFlexGrow(0);
        g.addColumn(Strivo.Movimiento::motivo).setHeader("Motivo").setFlexGrow(2);
        g.addColumn(m -> m.usuario() == null ? "" : m.usuario()).setHeader("Usuario").setFlexGrow(1);
        g.setItems(strivo.movimientos(e.idVariante()));
        Ui.lista(g).setAllRowsVisible(true);
        Responsivo.tarjetas(g, m -> new Tarjeta(m.tipo() + " · " + m.cantidad())
                .subtitulo(Formatos.fechaHora(m.fecha()))
                .dato("Motivo", m.motivo())
                .dato("Usuario", m.usuario()));
        g.setEmptyStateText("Sin movimientos todavía.");
        Ui.ver("Movimientos · " + e.descripcion(), g).addClassName("dialogo-ancho");
    }

    private void refrescar() {
        grid.setItems(strivo.existencias(buscar.getValue(), soloBajos.getValue()));
    }
}
