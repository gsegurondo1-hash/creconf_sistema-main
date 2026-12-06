package com.creconf.frontend.views.ventas;

import com.creconf.backend.dto.ClienteRequest;
import com.creconf.backend.dto.ClienteResponse;
import com.creconf.backend.service.ClienteService;
import com.creconf.frontend.views.comunes.*;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.textfield.TextField;

import java.util.function.Consumer;

/** Alta y edicion de un cliente (tambien se usa desde "Nuevo pedido"). */
public final class ClienteDialogo {

    private ClienteDialogo() {
    }

    /**
     * existente == null: cliente nuevo. idUsuario es quien esta conectado (UsuarioActual): queda
     * como "Registrado por" en los clientes nuevos.
     */
    public static void abrir(ClienteService clientes, Integer idUsuario, ClienteResponse existente,
                             Consumer<ClienteResponse> alGuardar) {
        TextField nombre = new TextField("Nombre / razón social");
        TextField documento = new TextField("Nº documento (CI/NIT)");
        TextField telefono = Teclados.telefono("Teléfono");
        var ciudad = Selectores.ciudad("Ciudad");
        DatePicker cumpleanos = Ui.fecha("Cumpleaños (opcional)");
        cumpleanos.setHelperText("Para el recordatorio del día de su cumpleaños.");

        FormularioDto<ClienteRequest> binder = new FormularioDto<>(ClienteRequest.class);
        binder.enlazar(nombre, "nombre");
        binder.enlazar(telefono, "telefono");
        binder.enlazar(documento, "nroDocumento");
        binder.enlazar(ciudad, "ciudad");
        binder.enlazar(cumpleanos, "fechaNacimiento");

        if (existente != null) {
            binder.readRecord(new ClienteRequest(existente.nombre(), existente.telefono(),
                    existente.nroDocumento(), existente.ciudad(), existente.fechaNacimiento()));
            documento.setReadOnly(true);
            documento.setHelperText("El documento no se cambia: identifica al cliente.");
        } else {
            ciudad.setValue("Santa Cruz de la Sierra");
        }

        FormLayout form = new FormLayout(nombre, documento, telefono, ciudad, cumpleanos);
        Ui.columnas(form, 2);
        form.setColspan(nombre, 2);

        Ui.dialogo(existente == null ? "Nuevo cliente" : "Editar cliente", form, "Guardar cliente", () -> {
            ClienteRequest datos = binder.writeRecord();
            ClienteResponse guardado = existente == null
                    ? clientes.registrar(datos, idUsuario)
                    : clientes.actualizarDatos(existente.idCliente(), datos);
            Ui.exito("Cliente «" + guardado.nombre() + "» guardado");
            alGuardar.accept(guardado);
        });
    }
}
