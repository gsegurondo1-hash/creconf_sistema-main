package com.creconf.frontend.views.catalogo;

import com.creconf.backend.dto.Comerciales;
import com.creconf.backend.seguridad.Roles;
import com.creconf.backend.service.ConveniosService;
import com.creconf.frontend.seguridad.UsuarioActual;
import com.creconf.frontend.views.Formatos;
import com.creconf.frontend.views.MainLayout;
import com.creconf.frontend.views.comunes.*;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.BigDecimalField;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import jakarta.annotation.security.RolesAllowed;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

/**
 * Promociones con vigencia (V20): descuento o recargo, en monto o porcentaje, por prenda o por
 * documento. Las crea el Administrador; el Asesor las ofrece en las proformas mientras estan vigentes.
 */
@Route(value = "promociones", layout = MainLayout.class)
@PageTitle("Promociones | CRECONF")
@RolesAllowed({Roles.ADMINISTRADOR})
public class PromocionesView extends VerticalLayout {

    private final ConveniosService convenios;
    private final UsuarioActual usuarioActual;
    private final Clock reloj;
    private final Grid<Comerciales.Promocion> grid = new Grid<>();

    public PromocionesView(ConveniosService convenios, UsuarioActual usuarioActual, Clock reloj) {
        this.convenios = convenios;
        this.usuarioActual = usuarioActual;
        this.reloj = reloj;
        setSizeFull();

        grid.addColumn(Comerciales.Promocion::nombre).setHeader("Promoción").setFlexGrow(2);
        grid.addColumn(Comerciales.Promocion::resumen).setHeader("Valor").setAutoWidth(true).setFlexGrow(0);
        var aplica = grid.addColumn(Comerciales.Promocion::aplica).setHeader("Se aplica").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(p -> Formatos.fecha(p.vigenteDesde()) + " – " + Formatos.fecha(p.vigenteHasta()))
                .setHeader("Vigencia").setAutoWidth(true).setFlexGrow(0);
        grid.addComponentColumn(this::estado).setHeader("Estado").setAutoWidth(true).setFlexGrow(0);
        Ui.anchoAcciones(grid.addComponentColumn(p -> Ui.acciones(acciones(p))).setHeader("Acciones"), 2);
        Responsivo.soloPc(aplica);
        Ui.lista(grid).setSizeFull();
        Responsivo.tarjetas(grid, p -> new Tarjeta(p.nombre() + " · " + p.resumen())
                .subtitulo(Formatos.fecha(p.vigenteDesde()) + " – " + Formatos.fecha(p.vigenteHasta()))
                .etiquetas(estado(p))
                .dato("Se aplica", p.aplica())
                .acciones(acciones(p)));
        grid.setEmptyStateText("Sin promociones. Crea la primera con «Nueva promoción».");

        add(Ui.encabezado("Promociones", Ui.primario("Nueva promoción", VaadinIcon.PLUS, e -> dialogo(null))),
                Ui.ayuda("Solo las vigentes se ofrecen en las proformas. Una vencida deja de ofrecerse sola."),
                grid);
        refrescar();
    }

    private Component estado(Comerciales.Promocion p) {
        LocalDate hoy = LocalDate.now(reloj);
        if (!p.habilitada()) {
            return Ui.etiqueta("Deshabilitada", Ui.Tono.APAGADO);
        }
        if (p.vigente()) {
            return Ui.etiqueta("Vigente", Ui.Tono.EXITO);
        }
        return p.vigenteDesde().isAfter(hoy) ? Ui.etiqueta("Próxima", Ui.Tono.INFO) : Ui.etiqueta("Vencida", Ui.Tono.APAGADO);
    }

    private List<Accion> acciones(Comerciales.Promocion p) {
        return List.of(
                Accion.de(VaadinIcon.EDIT, "Editar", () -> dialogo(p)),
                p.habilitada()
                        ? Accion.de(VaadinIcon.BAN, "Deshabilitar", () -> {
                            convenios.habilitarPromocion(p.idPromocion(), false);
                            refrescar();
                        }).peligro()
                        : Accion.de(VaadinIcon.CHECK, "Habilitar", () -> {
                            convenios.habilitarPromocion(p.idPromocion(), true);
                            refrescar();
                        }));
    }

    private void dialogo(Comerciales.Promocion existente) {
        TextField nombre = new TextField("Nombre");
        nombre.setPlaceholder("Promo flash, Aniversario…");
        Select<String> sentido = new Select<>();
        sentido.setLabel("Es un");
        sentido.setItems("Descuento", "Recargo");
        Select<String> tipoValor = new Select<>();
        tipoValor.setLabel("Valor en");
        tipoValor.setItems("Porcentaje", "Monto");
        BigDecimalField valor = new BigDecimalField("Valor");
        Select<String> aplica = new Select<>();
        aplica.setLabel("Se aplica");
        aplica.setItems("Por documento", "Por prenda");
        aplica.setHelperText("«Por prenda» multiplica un monto por la cantidad de prendas.");
        DatePicker desde = Ui.fecha("Vigente desde");
        DatePicker hasta = Ui.fecha("Vigente hasta");

        FormularioDto<Comerciales.PromocionRequest> binder = new FormularioDto<>(Comerciales.PromocionRequest.class);
        binder.enlazar(nombre, "nombre");
        binder.enlazar(tipoValor, "tipoValor");
        binder.enlazar(valor, "valor");
        binder.enlazar(sentido, "sentido");
        binder.enlazar(aplica, "aplica");
        binder.enlazar(desde, "vigenteDesde");
        binder.enlazar(hasta, "vigenteHasta");
        LocalDate hoy = LocalDate.now(reloj);
        binder.readRecord(existente == null
                ? new Comerciales.PromocionRequest("", "Porcentaje", null, "Descuento", "Por documento", hoy, hoy.plusDays(7))
                : new Comerciales.PromocionRequest(existente.nombre(), existente.tipoValor(), existente.valor(), existente.sentido(),
                existente.aplica(), existente.vigenteDesde(), existente.vigenteHasta()));

        FormLayout form = new FormLayout(nombre, sentido, tipoValor, valor, aplica, desde, hasta);
        Ui.columnas(form, 2);
        form.setColspan(nombre, 2);
        Ui.dialogo(existente == null ? "Nueva promoción" : "Editar promoción", form, "Guardar promoción", () -> {
            Comerciales.PromocionRequest r = binder.writeRecord();
            if (existente == null) {
                convenios.crearPromocion(r, usuarioActual.idUsuario());
            } else {
                convenios.actualizarPromocion(existente.idPromocion(), r);
            }
            Ui.exito("Promoción «" + r.nombre() + "» guardada");
            refrescar();
        });
    }

    private void refrescar() {
        grid.setItems(convenios.promociones());
    }
}
