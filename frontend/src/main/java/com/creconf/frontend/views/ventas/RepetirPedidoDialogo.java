package com.creconf.frontend.views.ventas;

import com.creconf.backend.dto.PedidoResponse;
import com.creconf.backend.dto.Repeticiones;
import com.creconf.backend.service.RepetirPedidoService;
import com.creconf.frontend.seguridad.UsuarioActual;
import com.creconf.frontend.views.Formatos;
import com.creconf.frontend.views.comunes.*;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.RouteParameters;

import java.time.Clock;
import java.time.LocalDate;

/** CU31 Repetir pedido anterior: vista previa de lo que se precarga y creación del pedido nuevo. */
final class RepetirPedidoDialogo {

    private RepetirPedidoDialogo() {
    }

    static void abrir(RepetirPedidoService servicio, UsuarioActual usuario, Clock reloj, Integer idPedido) {
        Repeticiones.Propuesta p = servicio.preparar(idPedido);
        Integer asesor = usuario.idEmpleado();
        if (asesor == null) {
            Ui.aviso("Tu cuenta no está registrada como empleado: no puedes registrar pedidos");
            return;
        }

        DatePicker entrega = Ui.fecha("Fecha de entrega estimada");
        entrega.setValue(p.fechaEntrega());
        entrega.setMin(LocalDate.now(reloj));

        Grid<Repeticiones.Linea> g = new Grid<>();
        g.addColumn(Repeticiones.Linea::descripcion).setHeader("Prenda").setFlexGrow(2);
        g.addColumn(Repeticiones.Linea::cantidad).setHeader("Cant.").setAutoWidth(true).setFlexGrow(0);
        g.addColumn(l -> Formatos.bs(l.precioAnterior())).setHeader("Precio anterior").setAutoWidth(true).setFlexGrow(0);
        g.addColumn(l -> Formatos.bs(l.precioVigente())).setHeader("Precio hoy").setAutoWidth(true).setFlexGrow(0);
        g.addColumn(l -> Formatos.bs(l.subtotal())).setHeader("Subtotal").setAutoWidth(true).setFlexGrow(0);
        g.setItems(p.lineas());
        g.setAllRowsVisible(true);
        Ui.lista(g);
        g.setAllRowsVisible(true);
        Responsivo.tarjetas(g, l -> new Tarjeta(l.descripcion())
                .dato("Cantidad", String.valueOf(l.cantidad()))
                .dato("Precio anterior", Formatos.bs(l.precioAnterior()))
                .dato("Precio hoy", Formatos.bs(l.precioVigente()))
                .dato("Subtotal", Formatos.bs(l.subtotal())));

        VerticalLayout contenido = new VerticalLayout();
        contenido.setPadding(false);
        contenido.add(Ui.ficha(
                Ui.dato("Pedido original", p.nroHojaOriginal()),
                Ui.dato("Cliente", p.cliente()),
                Ui.dato("Línea", p.linea()),
                Ui.dato("Observaciones", p.observaciones())));
        contenido.add(entrega, g, Ui.dato("Total (Bs)", Formatos.bs(p.total()) + " · " + p.prendas() + " prendas"));
        if (!p.omitidas().isEmpty()) {
            contenido.add(Ui.caja("No se incluyen: " + String.join("; ", p.omitidas()), Ui.Tono.ALERTA));
        }
        contenido.add(Ui.ayuda("Se crea un pedido nuevo con los precios de catálogo de hoy. Los pagos, el diseño y "
                + "la personalización por prenda no se copian."));

        Ui.dialogo("Repetir pedido " + p.nroHojaOriginal(), contenido, "Crear pedido", () -> {
            if (entrega.getValue() == null) {
                entrega.setInvalid(true);
                throw Ui.incompleto();
            }
            PedidoResponse nuevo = servicio.repetir(idPedido, entrega.getValue(), asesor, usuario.idUsuario());
            Ui.exito("Pedido " + nuevo.nroHoja() + " creado");
            UI.getCurrent().navigate(PedidoDetalleView.class,
                    new RouteParameters("id", String.valueOf(nuevo.idPedido())));
        });
    }
}
