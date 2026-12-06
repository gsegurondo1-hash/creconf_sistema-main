package com.creconf.frontend.views.ventas;

import com.creconf.backend.dto.ClienteRequest;
import com.creconf.backend.dto.ClienteResponse;
import com.creconf.backend.dto.EmpleadoResponse;
import com.creconf.backend.dto.PedidoResponse;
import com.creconf.backend.dto.Prospectos;
import com.creconf.backend.service.ClienteService;
import com.creconf.backend.service.EmpleadoService;
import com.creconf.backend.service.PedidoService;
import com.creconf.backend.service.ProductoService;
import com.creconf.backend.service.ProspectoService;
import com.creconf.backend.service.VarianteProductoService;
import com.creconf.frontend.seguridad.UsuarioActual;
import com.creconf.frontend.views.comunes.CampoImagen;
import com.creconf.frontend.views.comunes.EditorLineas;
import com.creconf.frontend.views.Formatos;
import com.creconf.frontend.views.comunes.FormularioDto;
import com.creconf.frontend.views.comunes.Selectores;
import com.creconf.frontend.views.comunes.Teclados;
import com.creconf.frontend.views.comunes.Ui;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.BigDecimalField;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.binder.ValidationException;

import java.time.Clock;
import java.time.LocalDate;
import java.util.function.Consumer;

/**
 * V28 — Prospectos (lo que pidio el cliente): "nuevo cliente" con su primer deposito, que inicia la
 * coordinacion del diseño y NO es todavia un pedido; confirmarlo como pedido cuando aprueba el diseño;
 * o descartarlo si no sigue.
 */
final class ProspectoDialogos {

    /** Tamaño maximo que se avisa en la pantalla (creconf.archivos.max-mb-imagen; luego se comprime). */
    private static final int MAX_MB = 10;

    private ProspectoDialogos() {
    }

    /** Datos del trabajo y del primer deposito (se reusan en los dos dialogos de alta). */
    private static final class Trabajo {
        final ComboBox<EmpleadoResponse> asesor;
        final Select<String> linea = new Select<>();
        final DatePicker fecha = Ui.fecha("Fecha tentativa de entrega");
        final TextArea descripcion = new TextArea("¿Qué quiere el cliente? (opcional)");
        final BigDecimalField monto = new BigDecimalField("Monto del depósito (Bs)");
        final Select<String> metodo = new Select<>();
        final TextField nroQr = new TextField("Nº de comprobante QR");
        final CampoImagen comprobante = new CampoImagen("Comprobante (imagen, opcional)", MAX_MB);
        final FormLayout form;

        Trabajo(EmpleadoService empleados, UsuarioActual usuario, Clock reloj) {
            asesor = CotizacionesView.selectorAsesor(empleados, usuario);
            linea.setLabel("Línea");
            linea.setItems(Selectores.LINEAS);
            linea.setValue("Premium");
            LocalDate hoy = LocalDate.now(reloj);
            fecha.setMin(hoy);
            fecha.setValue(hoy.plusDays(30));
            fecha.setHelperText("Se fija de verdad al confirmar el pedido.");
            descripcion.setMaxLength(2000);
            descripcion.setPlaceholder("Ej.: 25 conjuntos para el club, colores azul y blanco, con escudo…");
            monto.setHelperText("Anticipo de diseño: cuenta para el 50% cuando se confirme el pedido.");
            metodo.setLabel("Método de pago");
            metodo.setItems("Efectivo", "QR");
            metodo.setValue("Efectivo");
            nroQr.setMaxLength(100);
            Runnable segunMetodo = () -> nroQr.setVisible("QR".equals(metodo.getValue()));
            metodo.addValueChangeListener(e -> segunMetodo.run());
            segunMetodo.run();
            form = new FormLayout(asesor, linea, fecha, descripcion, monto, metodo, nroQr, comprobante);
            Ui.columnas(form, 3);
            form.setColspan(descripcion, 3);
            form.setColspan(comprobante, 3);
        }

        Prospectos.Nuevo datos(Integer idCliente) throws ValidationException {
            asesor.setInvalid(asesor.getValue() == null);
            fecha.setInvalid(fecha.getValue() == null);
            if (asesor.isInvalid() || fecha.isInvalid()) {
                throw Ui.incompleto();
            }
            return new Prospectos.Nuevo(idCliente, asesor.getValue().idEmpleado(), linea.getValue(), fecha.getValue(),
                    descripcion.getValue().isBlank() ? null : descripcion.getValue().trim());
        }

        /** null si no se escribio monto (prospecto sin deposito todavia). */
        Prospectos.Deposito deposito(boolean obligatorio) throws ValidationException {
            if (monto.getValue() == null && !obligatorio) {
                return null;
            }
            boolean qr = "QR".equals(metodo.getValue());
            monto.setInvalid(monto.getValue() == null || monto.getValue().signum() <= 0);
            nroQr.setInvalid(qr && nroQr.getValue().isBlank());
            if (monto.isInvalid() || nroQr.isInvalid()) {
                throw Ui.incompleto();
            }
            return new Prospectos.Deposito(monto.getValue(), metodo.getValue(), qr ? nroQr.getValue().trim() : null,
                    "Primer depósito");
        }
    }

    /**
     * "Nuevo cliente": sus datos y, si deja su primer deposito (lo normal), el prospecto con el anticipo de
     * diseño. Sin deposito se registra solo el cliente.
     */
    static void nuevoCliente(ClienteService clientes, ProspectoService prospectos, EmpleadoService empleados,
                             UsuarioActual usuario, Clock reloj, Consumer<ClienteResponse> soloCliente,
                             Consumer<PedidoResponse> conProspecto) {
        TextField nombre = new TextField("Nombre / razón social");
        TextField documento = new TextField("Nº documento (CI/NIT)");
        TextField telefono = Teclados.telefono("Teléfono");
        var ciudad = Selectores.ciudad("Ciudad");
        ciudad.setValue("Santa Cruz de la Sierra");
        DatePicker cumpleanos = Ui.fecha("Cumpleaños (opcional)");
        FormularioDto<ClienteRequest> binder = new FormularioDto<>(ClienteRequest.class);
        binder.enlazar(nombre, "nombre");
        binder.enlazar(telefono, "telefono");
        binder.enlazar(documento, "nroDocumento");
        binder.enlazar(ciudad, "ciudad");
        binder.enlazar(cumpleanos, "fechaNacimiento");
        FormLayout datosCliente = new FormLayout(nombre, documento, telefono, ciudad, cumpleanos);
        Ui.columnas(datosCliente, 2);
        datosCliente.setColspan(nombre, 2);

        Trabajo trabajo = new Trabajo(empleados, usuario, reloj);
        Checkbox conDeposito = new Checkbox("Deja su primer depósito (empieza la coordinación del diseño)", true);
        VerticalLayout seccionDeposito = new VerticalLayout(
                Ui.ayuda("Queda como PROSPECTO: todavía no es un pedido. Cuando el cliente apruebe el diseño, "
                        + "lo confirmas como pedido con sus prendas y precios."), trabajo.form);
        seccionDeposito.setPadding(false);
        conDeposito.addValueChangeListener(e -> seccionDeposito.setVisible(e.getValue()));

        VerticalLayout contenido = new VerticalLayout(new H3("Datos del cliente"), datosCliente, conDeposito, seccionDeposito);
        contenido.setPadding(false);
        Ui.dialogo("Nuevo cliente", contenido, "Registrar", () -> {
            ClienteRequest cliente = binder.writeRecord();
            if (!conDeposito.getValue()) {
                ClienteResponse c = clientes.registrar(cliente, usuario.idUsuario());
                Ui.exito("Cliente «" + c.nombre() + "» registrado");
                soloCliente.accept(c);
                return;
            }
            PedidoResponse p = prospectos.nuevoCliente(cliente, trabajo.datos(null), trabajo.deposito(true),
                    trabajo.comprobante.getValor(), usuario.idUsuario());
            Ui.exito("Cliente «" + p.nombreCliente() + "» registrado con su depósito. Prospecto " + p.nroHoja()
                    + ": ya puedes asignar el diseñador.");
            conProspecto.accept(p);
        }).addClassName("dialogo-ancho");
    }

    /** Prospecto de un cliente ya registrado (vuelve con otro trabajo), con su deposito opcional. */
    static void nuevo(ClienteService clientes, ProspectoService prospectos, EmpleadoService empleados,
                      UsuarioActual usuario, Clock reloj, Consumer<PedidoResponse> alCrear) {
        ComboBox<ClienteResponse> cliente = Selectores.cliente(clientes, "Cliente");
        cliente.setRequiredIndicatorVisible(true);
        cliente.setWidthFull();
        Trabajo trabajo = new Trabajo(empleados, usuario, reloj);
        trabajo.monto.setHelperText("Déjalo vacío si todavía no dejó depósito. Es anticipo de diseño: "
                + "cuenta para el 50% al confirmar el pedido.");

        VerticalLayout contenido = new VerticalLayout(cliente, trabajo.form);
        contenido.setPadding(false);
        Ui.dialogo("Nuevo prospecto", contenido, "Registrar prospecto", () -> {
            cliente.setInvalid(cliente.getValue() == null);
            if (cliente.isInvalid()) {
                throw Ui.incompleto();
            }
            PedidoResponse p = prospectos.nuevo(trabajo.datos(cliente.getValue().idCliente()), trabajo.deposito(false),
                    trabajo.comprobante.getValor(), usuario.idUsuario());
            Ui.exito("Prospecto " + p.nroHoja() + " registrado");
            alCrear.accept(p);
        }).addClassName("dialogo-ancho");
    }

    /** El cliente aprobo el diseño y confirmo: prendas, precios y fecha de entrega. Pasa a 'Coordinando Lista'. */
    static void confirmar(PedidoService pedidos, ProductoService productos, VarianteProductoService variantes,
                          UsuarioActual usuario, Clock reloj, PedidoResponse p, Consumer<PedidoResponse> alConfirmar) {
        Select<String> linea = new Select<>();
        linea.setLabel("Línea");
        linea.setItems(Selectores.LINEAS);
        linea.setValue(p.linea());
        DatePicker entrega = Ui.fecha("Fecha de entrega");
        LocalDate hoy = LocalDate.now(reloj);
        entrega.setMin(hoy);
        entrega.setValue(p.fechaEntregaEstimada().isBefore(hoy) ? hoy.plusDays(20) : p.fechaEntregaEstimada());
        entrega.setRequiredIndicatorVisible(true);
        TextField motivo = new TextField("Motivo del precio (si cobras menos que el catálogo)");
        motivo.setMaxLength(500);
        motivo.setPlaceholder("Ej.: descuento acordado por volumen, alianza con el club…");
        TextArea observaciones = new TextArea("Observaciones del pedido (opcional)");
        observaciones.setMaxLength(2000);
        FormLayout datos = new FormLayout(linea, entrega, motivo, observaciones);
        Ui.columnas(datos, 2);
        datos.setColspan(observaciones, 2);
        EditorLineas lineas = new EditorLineas(productos, variantes, true);

        VerticalLayout contenido = new VerticalLayout(
                Ui.ayuda("El cliente ya dejó " + Formatos.bs(p.montoAnticipo()) + " de anticipo de diseño (verificado): "
                        + "cuenta para el 50%. Al confirmar, el prospecto " + p.nroHoja()
                        + " se vuelve pedido con su número PED-… y pasa a «Coordinando Lista»."),
                datos, new H3("Prendas"), lineas);
        contenido.setPadding(false);
        Ui.dialogo("Confirmar pedido · " + p.nroHoja(), contenido, "Confirmar pedido", () -> {
            entrega.setInvalid(entrega.getValue() == null);
            if (entrega.isInvalid()) {
                throw Ui.incompleto();
            }
            if (lineas.estaVacio()) {
                Ui.aviso("Agrega al menos una prenda.");
                throw Ui.incompleto();
            }
            PedidoResponse c = pedidos.confirmarProspecto(p.idPedido(), new Prospectos.Confirmar(linea.getValue(),
                    entrega.getValue(), lineas.lineas(), motivo.getValue().isBlank() ? null : motivo.getValue().trim(),
                    observaciones.getValue().isBlank() ? null : observaciones.getValue().trim()), usuario.idUsuario());
            Ui.exito("Pedido " + c.nroHoja() + " confirmado por " + Formatos.bs(c.totalPedido())
                    + ". Siguiente paso: la lista de tallas.");
            alConfirmar.accept(c);
        }).addClassName("dialogo-ancho");
    }

    /** El cliente no siguio. El anticipo queda registrado (la devolucion se maneja aparte). */
    static void descartar(PedidoService pedidos, UsuarioActual usuario, PedidoResponse p, Runnable despues) {
        TextArea motivo = new TextArea("¿Por qué no siguió?");
        motivo.setMaxLength(500);
        motivo.setWidthFull();
        motivo.setRequiredIndicatorVisible(true);
        VerticalLayout contenido = new VerticalLayout(
                Ui.ayuda("El prospecto quedará «Cancelado» y ya no admitirá pagos. "
                        + (p.montoAnticipo().signum() > 0 ? "El anticipo de " + Formatos.bs(p.montoAnticipo())
                        + " queda registrado; si se devuelve, anótalo en el motivo." : "")), motivo);
        contenido.setPadding(false);
        Ui.dialogo("Descartar prospecto " + p.nroHoja(), contenido, "Descartar", () -> {
            motivo.setInvalid(motivo.getValue().isBlank());
            if (motivo.isInvalid()) {
                throw Ui.incompleto();
            }
            pedidos.descartarProspecto(p.idPedido(), motivo.getValue().trim(), usuario.idUsuario());
            Ui.exito("Prospecto descartado");
            despues.run();
        });
    }
}
