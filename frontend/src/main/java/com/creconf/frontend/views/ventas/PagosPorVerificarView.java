package com.creconf.frontend.views.ventas;

import com.creconf.backend.dto.PagoResponse;
import com.creconf.backend.seguridad.Roles;
import com.creconf.backend.service.PagoService;
import com.creconf.frontend.views.Formatos;
import com.creconf.frontend.views.MainLayout;
import com.creconf.frontend.views.comunes.*;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.AnchorTarget;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.function.SerializableRunnable;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouteParameters;
import jakarta.annotation.security.RolesAllowed;
import org.springframework.data.domain.PageRequest;

import java.util.List;

/** Bandeja de pagos QR pendientes: verificar (cuenta para el saldo) o rechazar. */
@Route(value = "pagos-por-verificar", layout = MainLayout.class)
@PageTitle("Pagos por verificar | CRECONF")
@RolesAllowed({Roles.ADMINISTRADOR, Roles.ASESOR})
public class PagosPorVerificarView extends VerticalLayout {

    private final PagoService pagos;
    private final Grid<PagoResponse> grid = new Grid<>();

    public PagosPorVerificarView(PagoService pagos, com.creconf.frontend.seguridad.UsuarioActual usuarioActual) {
        this.pagos = pagos;
        Integer yo = usuarioActual.idUsuario();
        setSizeFull();

        grid.addComponentColumn(this::enlacePedido).setHeader("Pedido").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(p -> Formatos.fechaHora(p.fechaPago())).setHeader("Fecha").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(p -> Formatos.bs(p.montoPagado())).setHeader("Monto").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(PagoResponse::nroComprobanteQr).setHeader("Nº comprobante").setFlexGrow(1);
        grid.addColumn(p -> p.tipoPago().getValorBd()).setHeader("Tipo").setAutoWidth(true).setFlexGrow(0);
        var registro = grid.addColumn(p -> p.registradoPor() == null ? "—" : p.registradoPor()).setHeader("Registró")
                .setAutoWidth(true).setFlexGrow(0);
        Responsivo.soloPc(registro);
        grid.addComponentColumn(p -> PagoDialogo.comprobante(pagos, p)).setHeader("Comprobante").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(p -> Formatos.bs(p.saldoPendientePedido())).setHeader("Saldo del pedido").setAutoWidth(true).setFlexGrow(0);
        Ui.anchoAcciones(grid.addComponentColumn(p -> Ui.acciones(verificacion(pagos, yo, p, this::refrescar))).setHeader("Acciones"), 2);
        Ui.lista(grid).setSizeFull();
        Responsivo.tarjetas(grid, p -> new Tarjeta(Formatos.bs(p.montoPagado()))
                .subtitulo(Formatos.fechaHora(p.fechaPago()))
                .dato("Pedido", enlacePedido(p))
                .dato("Nº comprobante", p.nroComprobanteQr())
                .dato("Tipo", p.tipoPago().getValorBd())
                .dato("Comprobante", PagoDialogo.comprobante(pagos, p))
                .dato("Saldo del pedido", Formatos.bs(p.saldoPendientePedido()))
                .dato("Registró", p.registradoPor())
                .botones(verificacion(pagos, yo, p, this::refrescar)));
        grid.setEmptyStateText("No hay pagos QR pendientes de verificación.");

        add(Ui.encabezado("Pagos por verificar", Ui.secundario("Actualizar", VaadinIcon.REFRESH, e -> refrescar())),
                Ui.ayuda("Un pago QR cuenta para el saldo del pedido recién cuando se verifica el comprobante. "
                        + "Abre la imagen del comprobante antes de verificarlo. Quien registró un pago no puede "
                        + "verificarlo: lo revisa otra persona (o el Administrador)."),
                grid);
        refrescar();
    }

    private void refrescar() {
        grid.setItems(q -> pagos.listarPendientesDeVerificacion(PageRequest.of(q.getPage(), q.getPageSize())).stream());
    }

    private Button enlacePedido(PagoResponse p) {
        Button hoja = new Button(p.nroHoja(), e -> getUI().ifPresent(ui -> ui.navigate(PedidoDetalleView.class,
                new RouteParameters("id", String.valueOf(p.idPedido())))));
        hoja.addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE);
        return hoja;
    }

    /**
     * Verificar / Rechazar, tambien usados en la pestaña Pagos del pedido. idUsuario es quien esta
     * conectado (V28: queda como quien verifico o rechazo; quien registro el pago no lo verifica).
     */
    static List<Accion> verificacion(PagoService pagos, Integer idUsuario, PagoResponse p, SerializableRunnable despues) {
        Accion verificar = Accion.de(VaadinIcon.CHECK_CIRCLE, "Verificar: el comprobante es válido", () -> {
            PagoResponse v = pagos.verificar(p.idPago(), idUsuario);
            Ui.exito(v.deProspecto() ? "Anticipo de diseño verificado"
                    : "Pago verificado. Saldo del pedido: " + Formatos.bs(v.saldoPendientePedido()));
            despues.run();
        }).exito();
        Accion rechazar = Accion.de(VaadinIcon.CLOSE_CIRCLE, "Rechazar el comprobante", () -> rechazarConMotivo(pagos,
                idUsuario, p, despues)).peligro();
        return List.of(verificar, rechazar);
    }

    private static void rechazarConMotivo(PagoService pagos, Integer idUsuario, PagoResponse p, SerializableRunnable despues) {
        com.vaadin.flow.component.textfield.TextArea motivo =
                new com.vaadin.flow.component.textfield.TextArea("¿Por qué se rechaza?");
        motivo.setMaxLength(500);
        motivo.setWidthFull();
        motivo.setRequiredIndicatorVisible(true);
        motivo.setPlaceholder("Ej.: el monto del comprobante no coincide, el comprobante es de otra fecha…");
        com.vaadin.flow.component.orderedlayout.VerticalLayout contenido = new com.vaadin.flow.component.orderedlayout.VerticalLayout(
                Ui.ayuda("El pago QR " + (p.nroComprobanteQr() == null ? "" : p.nroComprobanteQr() + " ")
                        + "de " + p.nroHoja() + " quedará «Rechazado» y no contará para el saldo. No se puede deshacer."),
                motivo);
        contenido.setPadding(false);
        Ui.dialogo("Rechazar pago de " + Formatos.bs(p.montoPagado()), contenido, "Rechazar pago", () -> {
            motivo.setInvalid(motivo.getValue().isBlank());
            if (motivo.isInvalid()) {
                throw Ui.incompleto();
            }
            pagos.rechazar(p.idPago(), idUsuario, motivo.getValue().trim());
            Ui.exito("Pago rechazado");
            despues.run();
        });
    }
}
