package com.creconf.frontend.views.produccion;

import com.creconf.backend.dto.*;
import com.creconf.backend.entity.EstadoPedido;
import com.creconf.backend.entity.EstadoReposicion;
import com.creconf.backend.entity.EtapaProduccion;
import com.creconf.backend.seguridad.Roles;
import com.creconf.backend.service.PedidoService;
import com.creconf.backend.service.ReposicionService;
import com.creconf.frontend.seguridad.UsuarioActual;
import com.creconf.frontend.views.Formatos;
import com.creconf.frontend.views.MainLayout;
import com.creconf.frontend.views.ventas.PedidoDetalleView;
import com.creconf.frontend.views.comunes.*;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.BigDecimalField;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import jakarta.annotation.security.RolesAllowed;
import org.springframework.data.domain.PageRequest;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * CU23 Gestionar reposiciones: fallas por prenda con area responsable, y su
 * seguimiento Pendiente → En Proceso → Rehecho → Aprobado (o Rechazado).
 */
@Route(value = "reposiciones", layout = MainLayout.class)
@PageTitle("Reposiciones | CRECONF")
@RolesAllowed({Roles.ADMINISTRADOR, Roles.PRODUCCION, Roles.ASESOR})
public class ReposicionesView extends VerticalLayout {

    static final List<String> AREAS = List.of("Corte", "Impresión", "Confección", "Plancha", "Diseño", "Ventas", "Proveedor");

    private final ReposicionService reposiciones;
    private final PedidoService pedidos;
    private final UsuarioActual usuarioActual;
    private final Grid<ReposicionResponse> grid = new Grid<>();

    public ReposicionesView(ReposicionService reposiciones, PedidoService pedidos, UsuarioActual usuarioActual) {
        this.reposiciones = reposiciones;
        this.pedidos = pedidos;
        this.usuarioActual = usuarioActual;
        setSizeFull();

        grid.addComponentColumn(r -> PedidoDetalleView.enlace(r.idPedido(), r.nroHoja())).setHeader("Pedido").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(ReposicionResponse::nombreProducto).setHeader("Producto").setFlexGrow(1);
        grid.addColumn(ReposicionResponse::cantidad).setHeader("Cant.").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(r -> r.etapaFalla() + " / " + r.areaResponsable()).setHeader("Etapa / área").setFlexGrow(1);
        grid.addColumn(ReposicionResponse::detalleFallo).setHeader("Falla").setFlexGrow(2);
        var reportada = grid.addColumn(r -> Formatos.fechaHora(r.fechaReporte())).setHeader("Reportada").setAutoWidth(true).setFlexGrow(0);
        grid.addComponentColumn(r -> Estados.reposicion(r.estado())).setHeader("Estado").setAutoWidth(true).setFlexGrow(0);
        grid.addComponentColumn(r -> Ui.botones(acciones(r), ButtonVariant.LUMO_SMALL)).setHeader("Cambiar a").setAutoWidth(true).setFlexGrow(0);
        Ui.lista(grid).setSizeFull();
        Responsivo.soloPc(reportada);
        Responsivo.tarjetas(grid, r -> new Tarjeta(r.nroHoja() + " · " + r.nombreProducto())
                .subtitulo(r.etapaFalla() + " / " + r.areaResponsable())
                .etiquetas(Estados.reposicion(r.estado()))
                .dato("Cantidad", String.valueOf(r.cantidad()))
                .dato("Reportada", Formatos.fechaHora(r.fechaReporte()))
                .dato("Reportó", r.nombreEmpleadoReporta())
                .dato("Costo estimado", r.costoEstimado() == null ? null : Formatos.bs(r.costoEstimado()))
                .nota(r.detalleFallo())
                .botones(acciones(r)));
        grid.setEmptyStateText("No hay reposiciones abiertas.");
        grid.setTooltipGenerator(r -> "Reportó " + r.nombreEmpleadoReporta()
                + (r.costoEstimado() == null ? "" : " · costo estimado " + Formatos.bs(r.costoEstimado())));

        add(Ui.encabezado("Reposiciones", Ui.primario("Registrar falla", VaadinIcon.PLUS, e -> registrar())),
                Ui.ayuda("Reposiciones abiertas. Un pedido no queda terminado mientras tenga reposiciones abiertas."),
                grid);
        refrescar();
    }

    private void refrescar() {
        grid.setItems(reposiciones.listarAbiertas());
    }

    /** Estados a los que puede pasar la reposicion (los finales piden confirmacion). */
    private List<Accion> acciones(ReposicionResponse r) {
        List<Accion> botones = new ArrayList<>();
        // el avance y el cierre (control de calidad) son de Producción y del Administrador;
        // Ventas registra la falla que reporta el cliente y sigue su estado
        if (!usuarioActual.esAdministrador() && !usuarioActual.tieneRol(Roles.PRODUCCION)) {
            return botones;
        }
        for (EstadoReposicion destino : EstadoReposicion.values()) {
            if (!r.estado().puedePasarA(destino)) {
                continue;
            }
            boolean final_ = destino == EstadoReposicion.APROBADO || destino == EstadoReposicion.RECHAZADO;
            Accion accion = Accion.de(icono(destino), destino.getValorBd(), () -> {
                Runnable cambiar = () -> {
                    reposiciones.cambiarEstado(r.idReposicion(), destino);
                    Ui.exito("Reposición en «" + destino.getValorBd() + "»");
                    refrescar();
                };
                if (final_) {
                    Ui.confirmar("Reposición de " + r.nroHoja() + " → " + destino.getValorBd(),
                            "La reposición quedará cerrada como «" + destino.getValorBd() + "». No se puede deshacer.",
                            destino.getValorBd(), cambiar);
                } else {
                    cambiar.run();
                }
            });
            botones.add(destino == EstadoReposicion.RECHAZADO ? accion.peligro() : accion);
        }
        return botones;
    }

    private static VaadinIcon icono(EstadoReposicion destino) {
        return switch (destino) {
            case PENDIENTE -> VaadinIcon.CLOCK;
            case EN_PROCESO -> VaadinIcon.PLAY;
            case REHECHO -> VaadinIcon.WRENCH;
            case APROBADO -> VaadinIcon.CHECK;
            case RECHAZADO -> VaadinIcon.CLOSE;
        };
    }

    private void registrar() {
        ComboBox<PedidoResumenResponse> pedido = new ComboBox<>("Pedido");
        List<PedidoResumenResponse> candidatos = new ArrayList<>();
        for (EstadoPedido e : List.of(EstadoPedido.EN_PRODUCCION, EstadoPedido.LISTO_PARA_DESPACHO)) {
            candidatos.addAll(pedidos.buscar(e, null, false, PageRequest.of(0, 200)).getContent());
        }
        pedido.setItems(candidatos);
        pedido.setItemLabelGenerator(p -> p.nroHoja() + " · " + p.nombreCliente());
        pedido.setRequiredIndicatorVisible(true);
        pedido.setHelperText("Solo pedidos en producción o listos para despacho.");

        ComboBox<DetallePedidoResponse> producto = new ComboBox<>("Producto");
        producto.setItemLabelGenerator(d -> d.nombreProducto());
        producto.setRequiredIndicatorVisible(true);
        pedido.addValueChangeListener(e -> {
            producto.clear();
            if (e.getValue() != null) {
                // un producto por fila aunque tenga varias tallas
                Map<Integer, DetallePedidoResponse> unicos = new LinkedHashMap<>();
                pedidos.buscarPorId(e.getValue().idPedido()).detalles().forEach(d -> unicos.putIfAbsent(d.idProducto(), d));
                producto.setItems(unicos.values());
            }
        });

        Select<String> etapa = new Select<>();
        etapa.setLabel("Etapa donde se detectó");
        etapa.setItems(Arrays.stream(EtapaProduccion.values()).map(EtapaProduccion::getValorBd).toList());
        Select<String> area = new Select<>();
        area.setLabel("Área responsable");
        area.setItems(AREAS);
        IntegerField cantidad = new IntegerField("Prendas a rehacer");
        cantidad.setMin(1);
        cantidad.setValue(1);
        cantidad.setStepButtonsVisible(true);
        TextArea detalle = new TextArea("Detalle de la falla");
        TextField foto = new TextField("Foto de evidencia (enlace, opcional)");
        BigDecimalField costo = new BigDecimalField("Costo estimado Bs (opcional)");

        FormularioDto<ReposicionRequest> binder = new FormularioDto<>(ReposicionRequest.class);
        binder.enlazar(etapa, "etapaFalla");
        binder.enlazar(area, "areaResponsable");
        binder.enlazar(cantidad, "cantidad");
        binder.enlazar(detalle, "detalleFallo");
        binder.enlazar(foto, "fotoEvidenciaUrl");
        binder.enlazar(costo, "costoEstimado");

        FormLayout form = new FormLayout(pedido, producto, etapa, area, cantidad, costo, detalle, foto);
        Ui.columnas(form, 2);
        form.setColspan(detalle, 2);
        form.setColspan(foto, 2);

        Ui.dialogo("Registrar falla (reposición)", form, "Registrar", () -> {
            pedido.setInvalid(pedido.getValue() == null);
            producto.setInvalid(producto.getValue() == null);
            if (!binder.valido() || pedido.isInvalid() || producto.isInvalid()) {
                throw Ui.incompleto();
            }
            ReposicionResponse r = reposiciones.registrar(new ReposicionRequest(pedido.getValue().idPedido(),
                    producto.getValue().idProducto(), usuarioActual.idEmpleado(), area.getValue(), etapa.getValue(),
                    cantidad.getValue(), detalle.getValue().trim(),
                    foto.getValue().isBlank() ? null : foto.getValue().trim(), costo.getValue()));
            Ui.exito("Reposición registrada para " + r.nroHoja());
            refrescar();
        });
    }
}
