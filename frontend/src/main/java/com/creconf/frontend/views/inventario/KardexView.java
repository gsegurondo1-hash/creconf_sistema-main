package com.creconf.frontend.views.inventario;

import com.creconf.backend.dto.Exportacion;
import com.creconf.backend.dto.InsumoResponse;
import com.creconf.backend.exception.ReglaDeNegocioException;
import com.creconf.backend.service.ExportacionService;
import com.creconf.backend.dto.KardexResponse;
import com.creconf.backend.dto.MovimientoRequest;
import com.creconf.backend.dto.MovimientoResponse;
import com.creconf.backend.entity.TipoMovimiento;
import com.creconf.backend.seguridad.Roles;
import com.creconf.backend.service.InsumoService;
import com.creconf.backend.service.InventarioService;
import com.creconf.frontend.seguridad.UsuarioActual;
import com.creconf.frontend.views.Formatos;
import com.creconf.frontend.views.MainLayout;
import com.creconf.frontend.views.comunes.*;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.radiobutton.RadioButtonGroup;
import com.vaadin.flow.component.textfield.BigDecimalField;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import jakarta.annotation.security.RolesAllowed;

import java.util.List;

/**
 * Kardex de un insumo (CU25): cada entrada y salida con su saldo, quien la
 * hizo y de donde vino (compra, consumo de un pedido o ajuste manual).
 */
@Route(value = "kardex", layout = MainLayout.class)
@PageTitle("Kardex | CRECONF")
@RolesAllowed({Roles.ADMINISTRADOR, Roles.ALMACEN})
public class KardexView extends VerticalLayout implements BeforeEnterObserver {

    private final InsumoService insumos;
    private final InventarioService inventario;
    private final UsuarioActual usuarioActual;
    private final ComboBox<InsumoResponse> insumo;
    private final Div resumen = new Div();
    private final Grid<MovimientoResponse> grid = new Grid<>();

    public KardexView(InsumoService insumos, InventarioService inventario, UsuarioActual usuarioActual,
                      ExportacionService exportacion) {
        this.insumos = insumos;
        this.inventario = inventario;
        this.usuarioActual = usuarioActual;
        setSizeFull();

        insumo = Selectores.insumo(insumos, "Insumo");
        insumo.addClassName("filtro-ancho");
        insumo.addValueChangeListener(e -> refrescar());

        grid.addColumn(m -> Formatos.fechaHora(m.fechaHora())).setHeader("Fecha").setAutoWidth(true).setFlexGrow(0);
        grid.addComponentColumn(m -> Ui.etiqueta(m.tipo().getValorBd(),
                m.tipo() == TipoMovimiento.ENTRADA ? Ui.Tono.EXITO : Ui.Tono.ALERTA)).setHeader("Tipo").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(m -> (m.tipo() == TipoMovimiento.ENTRADA ? "+" : "−") + m.cantidad().stripTrailingZeros().toPlainString())
                .setHeader("Cantidad").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(m -> m.saldo().stripTrailingZeros().toPlainString()).setHeader("Saldo").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(KardexView::origen).setHeader("Origen").setAutoWidth(true).setFlexGrow(0);
        var usuario = grid.addColumn(MovimientoResponse::nombreUsuario).setHeader("Usuario").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(MovimientoResponse::observaciones).setHeader("Observaciones").setFlexGrow(1);
        Ui.lista(grid).setSizeFull();
        Responsivo.soloPc(usuario);
        Responsivo.tarjetas(grid, m -> new Tarjeta(Formatos.fechaHora(m.fechaHora()))
                .subtitulo(origen(m))
                .etiquetas(Ui.etiqueta(m.tipo().getValorBd(), m.tipo() == TipoMovimiento.ENTRADA ? Ui.Tono.EXITO : Ui.Tono.ALERTA))
                .dato("Cantidad", (m.tipo() == TipoMovimiento.ENTRADA ? "+" : "−") + m.cantidad().stripTrailingZeros().toPlainString())
                .dato("Saldo", m.saldo().stripTrailingZeros().toPlainString())
                .dato("Usuario", m.nombreUsuario())
                .nota(m.observaciones()));
        grid.setEmptyStateText("Elige un insumo para ver sus movimientos.");

        add(Ui.encabezado("Kardex", Descargas.botones(exportacion, usuarioActual, this::tabla), Ui.primario("Ajuste manual", VaadinIcon.EXCHANGE, e -> {
                    if (insumo.getValue() == null) {
                        Ui.aviso("Primero elige el insumo.");
                        return;
                    }
                    ajustar(inventario, usuarioActual, insumo.getValue(), this::refrescar);
                })),
                Ui.filtros(insumo), resumen, grid);
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        event.getLocation().getQueryParameters().getSingleParameter("insumo")
                .map(Integer::valueOf).map(insumos::buscarPorId).ifPresent(insumo::setValue);
    }

    private void refrescar() {
        resumen.removeAll();
        if (insumo.getValue() == null) {
            grid.setItems(List.of());
            return;
        }
        KardexResponse k = inventario.kardex(insumo.getValue().idInsumo());
        resumen.add(Ui.ficha(
                Ui.dato("Existencias", k.existenciasActuales().stripTrailingZeros().toPlainString() + " " + k.unidadMedida()),
                Ui.dato("Stock mínimo", k.stockMinimo().stripTrailingZeros().toPlainString() + " " + k.unidadMedida()),
                Ui.dato("Estado", Estados.stock(k.existenciasActuales(), k.stockMinimo())),
                Ui.dato("Movimientos", String.valueOf(k.movimientos().size()))));
        resumen.setWidthFull();
        grid.setItems(k.movimientos());
    }

    /** Movimientos del insumo elegido; la cantidad va con signo (salidas en negativo) para poder sumarla. */
    private Exportacion.Tabla tabla() {
        if (insumo.getValue() == null) {
            throw new ReglaDeNegocioException("Primero elige el insumo.");
        }
        KardexResponse k = inventario.kardex(insumo.getValue().idInsumo());
        return new Exportacion.Tabla("Kardex " + k.nombre(),
                (k.codigoSku() == null ? "" : "SKU " + k.codigoSku() + " · ") + "Existencias: "
                        + k.existenciasActuales().stripTrailingZeros().toPlainString() + " " + k.unidadMedida(),
                List.of(Exportacion.Columna.fechaHora("Fecha"), Exportacion.Columna.texto("Tipo"),
                        Exportacion.Columna.numero("Cantidad (" + k.unidadMedida() + ")"),
                        Exportacion.Columna.numero("Saldo"), Exportacion.Columna.texto("Origen"),
                        Exportacion.Columna.texto("Usuario"), Exportacion.Columna.texto("Observaciones")),
                k.movimientos().stream().map(m -> java.util.Arrays.<Object>asList(m.fechaHora(), m.tipo().getValorBd(),
                        m.tipo() == TipoMovimiento.ENTRADA ? m.cantidad() : m.cantidad().negate(), m.saldo(),
                        origen(m), m.nombreUsuario(), m.observaciones())).toList());
    }

    private static String origen(MovimientoResponse m) {
        return m.idCompra() != null ? "Compra #" + m.idCompra()
                : m.nroHojaPedido() != null ? "Pedido " + m.nroHojaPedido() : "Ajuste manual";
    }

    /** Ajuste manual con motivo obligatorio; lo firma el usuario conectado. */
    static void ajustar(InventarioService inventario, UsuarioActual usuarioActual, InsumoResponse i, Runnable despues) {
        RadioButtonGroup<TipoMovimiento> tipo = new RadioButtonGroup<>("Tipo");
        tipo.setItems(TipoMovimiento.values());
        tipo.setItemLabelGenerator(t -> t == TipoMovimiento.ENTRADA ? "Entrada (suma)" : "Salida (resta)");
        BigDecimalField cantidad = new BigDecimalField("Cantidad (" + i.unidadMedida() + ")");
        TextArea motivo = new TextArea("Motivo del ajuste");
        motivo.setPlaceholder("Ej.: conteo físico, merma, devolución…");

        FormularioDto<MovimientoRequest> binder = new FormularioDto<>(MovimientoRequest.class);
        binder.enlazar(tipo, "tipo");
        binder.enlazar(cantidad, "cantidad");
        binder.enlazar(motivo, "observaciones");
        tipo.setValue(TipoMovimiento.ENTRADA);

        FormLayout form = new FormLayout(tipo, cantidad, motivo);
        form.setColspan(motivo, 2);
        Ui.dialogo("Ajuste manual · " + i.nombre(), new VerticalLayout(
                Ui.ayuda("Existencias actuales: " + i.existenciasActuales().stripTrailingZeros().toPlainString() + " "
                        + i.unidadMedida() + ". El ajuste queda registrado a tu nombre en el kardex."), form), "Registrar ajuste", () -> {
            if (!binder.valido()) {
                throw Ui.incompleto();
            }
            MovimientoResponse m = inventario.registrarMovimiento(new MovimientoRequest(i.idInsumo(),
                    usuarioActual.idUsuario(), tipo.getValue(), cantidad.getValue(), motivo.getValue().trim()));
            Ui.exito("Ajuste registrado. Nuevo saldo: " + m.saldo().stripTrailingZeros().toPlainString() + " " + i.unidadMedida());
            despues.run();
        });
    }
}
