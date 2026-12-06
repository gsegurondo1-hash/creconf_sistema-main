package com.creconf.frontend.views.ventas;

import com.creconf.backend.dto.ClienteResponse;
import com.creconf.backend.dto.EmpleadoResponse;
import com.creconf.backend.dto.PedidoRequest;
import com.creconf.backend.dto.PedidoResponse;
import com.creconf.backend.seguridad.Roles;
import com.creconf.backend.service.*;
import com.creconf.frontend.seguridad.UsuarioActual;
import com.creconf.frontend.views.Formatos;
import com.creconf.frontend.views.MainLayout;
import com.creconf.frontend.views.comunes.EditorLineas;
import com.creconf.frontend.views.comunes.Selectores;
import com.creconf.frontend.views.comunes.Ui;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouteParameters;
import jakarta.annotation.security.RolesAllowed;

import java.time.Clock;
import java.time.LocalDate;

/**
 * CU15 Registrar pedido: cliente, asesor, linea, fecha de entrega y lineas
 * con personalizacion por prenda. El total definitivo lo calcula el backend.
 */
@Route(value = "pedidos/nuevo", layout = MainLayout.class)
@PageTitle("Nuevo pedido | CRECONF")
@RolesAllowed({Roles.ADMINISTRADOR, Roles.ASESOR})
public class NuevoPedidoView extends VerticalLayout {

    public NuevoPedidoView(PedidoService pedidos, ClienteService clientes, EmpleadoService empleados,
                           ProductoService productos, VarianteProductoService variantes,
                           UsuarioActual usuarioActual, Clock reloj) {
        setWidthFull();

        ComboBox<ClienteResponse> cliente = Selectores.cliente(clientes, "Cliente");
        cliente.setRequiredIndicatorVisible(true);
        Button nuevoCliente = Ui.icono(VaadinIcon.PLUS_CIRCLE, "Registrar un cliente nuevo",
                e -> ClienteDialogo.abrir(clientes, usuarioActual.idUsuario(), null, cliente::setValue));
        HorizontalLayout filaCliente = new HorizontalLayout(cliente, nuevoCliente);
        filaCliente.setAlignItems(FlexComponent.Alignment.BASELINE);
        filaCliente.expand(cliente);

        ComboBox<EmpleadoResponse> asesor = CotizacionesView.selectorAsesor(empleados, usuarioActual);
        Select<String> linea = new Select<>();
        linea.setLabel("Línea");
        linea.setItems(Selectores.LINEAS);
        linea.setValue("Premium");
        linea.setRequiredIndicatorVisible(true);

        LocalDate hoy = LocalDate.now(reloj);
        DatePicker entrega = Ui.fecha("Fecha de entrega estimada");
        entrega.setMin(hoy);
        entrega.setValue(hoy.plusDays(20));
        entrega.setRequiredIndicatorVisible(true);

        TextField nroHoja = new TextField("Nº de hoja (opcional)");
        nroHoja.setPlaceholder("Se genera solo: PED-" + hoy.getYear() + "-…");
        nroHoja.setMaxLength(30);
        TextArea observaciones = new TextArea("Observaciones");
        observaciones.setPlaceholder("Ej.: logo del club en el pecho, cuello en V…");
        TextField motivoPrecio = new TextField("Motivo del precio (si cobras menos que el catálogo)");
        motivoPrecio.setMaxLength(500);
        motivoPrecio.setPlaceholder("Ej.: descuento acordado por volumen, alianza con el club…");

        FormLayout datos = new FormLayout(filaCliente, asesor, linea, entrega, nroHoja, observaciones, motivoPrecio);
        Ui.columnas(datos, 3);
        datos.setColspan(filaCliente, 2);
        datos.setColspan(observaciones, 3);
        datos.setColspan(motivoPrecio, 3);

        EditorLineas lineas = new EditorLineas(productos, variantes, true);

        Runnable registrar = () -> {
            cliente.setInvalid(cliente.getValue() == null);
            asesor.setInvalid(asesor.getValue() == null);
            entrega.setInvalid(entrega.getValue() == null);
            if (cliente.isInvalid() || asesor.isInvalid() || entrega.isInvalid()) {
                Ui.aviso("Completa los campos marcados.");
                return;
            }
            if (lineas.estaVacio()) {
                Ui.aviso("Agrega al menos una línea al pedido.");
                return;
            }
            PedidoResponse p = pedidos.registrar(new PedidoRequest(
                    nroHoja.getValue().isBlank() ? null : nroHoja.getValue().trim(),
                    cliente.getValue().idCliente(), asesor.getValue().idEmpleado(), linea.getValue(),
                    entrega.getValue(), observaciones.getValue().isBlank() ? null : observaciones.getValue().trim(),
                    lineas.lineas(), motivoPrecio.getValue().isBlank() ? null : motivoPrecio.getValue().trim()),
                    usuarioActual.idUsuario());
            Ui.exito("Pedido " + p.nroHoja() + " registrado por " + Formatos.bs(p.totalPedido()));
            getUI().ifPresent(ui -> ui.navigate(PedidoDetalleView.class,
                    new RouteParameters("id", String.valueOf(p.idPedido()))));
        };
        Runnable cancelar = () -> getUI().ifPresent(ui -> ui.navigate(PedidosView.class));

        // PC y tablet: botones arriba. Celular: abajo, fijos, para no subir despues de cargar las prendas.
        Button cancelarArriba = Ui.secundario("Cancelar", null, e -> cancelar.run());
        Button registrarArriba = Ui.primario("Registrar pedido", VaadinIcon.CHECK, e -> registrar.run());
        cancelarArriba.addClassName("no-celular");
        registrarArriba.addClassName("no-celular");
        Div abajo = new Div(Ui.secundario("Cancelar", null, e -> cancelar.run()),
                Ui.primario("Registrar", VaadinIcon.CHECK, e -> registrar.run()));
        abajo.addClassNames("barra-acciones", "solo-celular");

        add(Ui.encabezado("Nuevo pedido", cancelarArriba, registrarArriba),
                new H3("Datos del pedido"),
                datos,
                new H3("Prendas"),
                Ui.ayuda("Elige producto, talla/color y cantidad. Si dejas el precio vacío se cobra el de catálogo. "
                        + "Con «Personalizar» cargas el dorsal y el nombre de cada prenda."),
                lineas,
                abajo);
    }
}
