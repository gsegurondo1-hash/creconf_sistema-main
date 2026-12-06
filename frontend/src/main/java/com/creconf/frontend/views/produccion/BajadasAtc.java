package com.creconf.frontend.views.produccion;

import com.creconf.backend.dto.Taller;
import com.creconf.backend.service.TallerService;
import com.creconf.frontend.views.Formatos;
import com.creconf.frontend.views.comunes.Responsivo;
import com.creconf.frontend.views.comunes.Tarjeta;
import com.creconf.frontend.views.comunes.Ui;
import com.creconf.frontend.views.ventas.PedidoDetalleView;
import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;

/**
 * Planilla "Control de pedidos listos – ATC" (COD. 140502): las ultimas bajadas del taller a
 * Atencion al Cliente, completas o no, con hora de salida, quien entrega y quien recibe.
 */
class BajadasAtc extends VerticalLayout {

    private final TallerService taller;
    private final Grid<Taller.Bajada> grid = new Grid<>();

    BajadasAtc(TallerService taller) {
        this.taller = taller;
        setPadding(false);
        grid.addColumn(b -> Formatos.fechaHora(b.fecha())).setHeader("Salida").setAutoWidth(true).setFlexGrow(0);
        grid.addComponentColumn(b -> PedidoDetalleView.enlace(b.idPedido(), b.nroHoja())).setHeader("Pedido").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(Taller.Bajada::cliente).setHeader("Cliente").setFlexGrow(2);
        grid.addColumn(b -> (b.prendasContadas() == null ? "—" : b.prendasContadas()) + " de " + b.prendasPedido())
                .setHeader("Prendas").setAutoWidth(true).setFlexGrow(0);
        grid.addComponentColumn(b -> b.completo() ? Ui.etiqueta("Completo · bajó", Ui.Tono.EXITO)
                : Ui.etiqueta("Incompleto · no bajó", Ui.Tono.ALERTA)).setHeader("Verificación").setAutoWidth(true).setFlexGrow(0);
        var entrega = grid.addColumn(Taller.Bajada::entrega).setHeader("Entrega").setFlexGrow(1);
        var recibe = grid.addColumn(b -> b.recibe() == null ? "—" : b.recibe()).setHeader("Recibe").setFlexGrow(1);
        grid.addColumn(b -> b.observacion() == null ? "" : b.observacion()).setHeader("Observación").setFlexGrow(2);
        Ui.lista(grid).setAllRowsVisible(true);
        Responsivo.soloPc(entrega, recibe);
        Responsivo.tarjetas(grid, b -> new Tarjeta(b.nroHoja())
                .subtitulo(b.cliente())
                .etiquetas(b.completo() ? Ui.etiqueta("Completo · bajó", Ui.Tono.EXITO) : Ui.etiqueta("Incompleto · no bajó", Ui.Tono.ALERTA))
                .dato("Salida", Formatos.fechaHora(b.fecha()))
                .dato("Prendas", (b.prendasContadas() == null ? "—" : b.prendasContadas()) + " de " + b.prendasPedido())
                .dato("Entrega", b.entrega())
                .dato("Recibe", b.recibe())
                .nota(b.observacion()));
        grid.setEmptyStateText("Aún no se bajaron pedidos a Atención al Cliente.");
        Span ayuda = new Span("Reemplaza la planilla «Control de pedidos listos – ATC» (COD. 140502). Si un pedido no estaba "
                + "completo, no se bajó y quedó la observación.");
        ayuda.addClassName("texto-ayuda");
        add(ayuda, grid);
    }

    @Override
    protected void onAttach(AttachEvent e) {
        grid.setItems(taller.bajadasRecientes(200));
    }
}
