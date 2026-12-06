package com.creconf.frontend.views.despacho;

import com.creconf.backend.config.TiempoConfig;
import com.creconf.backend.dto.DespachoResponse;
import com.creconf.backend.dto.Despachos;
import com.creconf.backend.dto.PedidoResumenResponse;
import com.creconf.backend.dto.ProgramarDespachoRequest;
import com.creconf.backend.entity.EstadoDespacho;
import com.creconf.backend.entity.EstadoPedido;
import com.creconf.backend.entity.TipoEntrega;
import com.creconf.backend.seguridad.Roles;
import com.creconf.backend.service.ClienteService;
import com.creconf.backend.service.DespachoService;
import com.creconf.backend.service.PedidoService;
import com.creconf.frontend.seguridad.UsuarioActual;
import com.creconf.frontend.views.Formatos;
import com.creconf.frontend.views.MainLayout;
import com.creconf.frontend.views.comunes.*;
import com.creconf.frontend.views.ventas.PedidoDetalleView;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.datetimepicker.DateTimePicker;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.tabs.TabSheet;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import jakarta.annotation.security.RolesAllowed;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Despacho (CU27 + Fase 3.8, delivery propio): seguimiento por vistas (en espera, listos sin recoger,
 * delivery en ruta, envios nacionales, con retraso, entregados), agenda semanal y pedidos listos por
 * programar. Salida con repartidor o numero de guia y hora del sistema; tiempo en ruta; entrega con
 * quien recibe y constancia en PDF. Solo se entrega con el saldo en cero.
 * Lo usan Almacen (despacho) y Ventas/ATC (el cliente recoge en oficina).
 */
@Route(value = "despachos", layout = MainLayout.class)
@PageTitle("Despacho | CRECONF")
@RolesAllowed({Roles.ADMINISTRADOR, Roles.ALMACEN, Roles.ASESOR})
public class DespachosView extends VerticalLayout implements BeforeEnterObserver {

    /** Fecha corta en la tabla ("15/11 16:29"): el dia de la semana ya va delante. */
    private static final java.time.format.DateTimeFormatter CORTA = java.time.format.DateTimeFormatter.ofPattern("dd/MM HH:mm");

    private final DespachoService despachos;
    private final PedidoService pedidos;
    private final ClienteService clientes;
    private final UsuarioActual usuarioActual;
    private final Clock reloj;

    private LocalDate lunes;
    private final Span semana = new Span();
    private Despachos.Vista vista = Despachos.Vista.EN_ESPERA;
    private final Div vistas = new Div();
    private final Map<Despachos.Vista, Button> botonesVista = new EnumMap<>(Despachos.Vista.class);
    private final Span ayudaVista = new Span();
    private final TextField busqueda;
    private final Grid<DespachoResponse> seguimiento = new Grid<>();
    private final Grid<DespachoResponse> agenda = new Grid<>();
    private final Grid<PedidoResumenResponse> porProgramar = new Grid<>();
    private final TabSheet pestanas = new TabSheet();

    public DespachosView(DespachoService despachos, PedidoService pedidos, ClienteService clientes,
                         UsuarioActual usuarioActual, Clock reloj) {
        this.despachos = despachos;
        this.pedidos = pedidos;
        this.clientes = clientes;
        this.usuarioActual = usuarioActual;
        this.reloj = reloj;
        this.lunes = LocalDate.now(reloj).with(DayOfWeek.MONDAY);
        setSizeFull();

        // ---- seguimiento por vistas
        vistas.addClassName("vistas-despacho");
        for (Despachos.Vista v : Despachos.Vista.values()) {
            Button b = new Button(v.titulo(), e -> {
                vista = v;
                refrescar();
            });
            b.addThemeVariants(ButtonVariant.LUMO_SMALL);
            botonesVista.put(v, b);
            vistas.add(b);
        }
        ayudaVista.addClassName("texto-ayuda");
        busqueda = Ui.busqueda("Buscar por pedido, cliente, repartidor o guía", this::refrescar);
        columnas(seguimiento);
        VerticalLayout vistaSeguimiento = new VerticalLayout(vistas, ayudaVista, Ui.filtros(busqueda), seguimiento);
        vistaSeguimiento.setPadding(false);
        vistaSeguimiento.setSizeFull();

        // ---- agenda semanal
        columnas(agenda);
        agenda.setEmptyStateText("No hay entregas esta semana.");
        Button anterior = Ui.icono(VaadinIcon.ANGLE_LEFT, "Semana anterior", e -> moverSemana(-1));
        Button siguiente = Ui.icono(VaadinIcon.ANGLE_RIGHT, "Semana siguiente", e -> moverSemana(1));
        Button hoy = new Button("Esta semana", e -> {
            lunes = LocalDate.now(reloj).with(DayOfWeek.MONDAY);
            refrescar();
        });
        hoy.addThemeVariants(ButtonVariant.LUMO_SMALL);
        HorizontalLayout nav = new HorizontalLayout(anterior, semana, siguiente, hoy);
        nav.setAlignItems(FlexComponent.Alignment.CENTER);
        nav.addClassName("nav-semana");
        semana.addClassName("titulo-semana");
        VerticalLayout vistaSemana = new VerticalLayout(nav, agenda);
        vistaSemana.setPadding(false);
        vistaSemana.setSizeFull();

        // ---- listos sin programar
        porProgramar.addComponentColumn(p -> PedidoDetalleView.enlace(p.idPedido(), p.nroHoja())).setHeader("Pedido").setAutoWidth(true).setFlexGrow(0);
        porProgramar.addColumn(PedidoResumenResponse::nombreCliente).setHeader("Cliente").setFlexGrow(2);
        porProgramar.addColumn(PedidoResumenResponse::prendasAEntregar).setHeader("Prendas").setAutoWidth(true).setFlexGrow(0);
        porProgramar.addColumn(p -> Formatos.fecha(p.fechaEntregaEstimada())).setHeader("Entrega comprometida").setAutoWidth(true).setFlexGrow(0);
        porProgramar.addComponentColumn(p -> saldo(p.saldoPendiente())).setHeader("Saldo").setAutoWidth(true).setFlexGrow(0);
        porProgramar.addComponentColumn(p -> Ui.primario("Programar entrega", VaadinIcon.CALENDAR_CLOCK, e -> programar(p)))
                .setAutoWidth(true).setFlexGrow(0);
        Ui.lista(porProgramar).setSizeFull();
        Responsivo.tarjetas(porProgramar, p -> new Tarjeta(p.nroHoja())
                .subtitulo(p.nombreCliente())
                .etiquetas(saldo(p.saldoPendiente()))
                .dato("Prendas", String.valueOf(p.prendasAEntregar()))
                .dato("Entrega comprometida", Formatos.fecha(p.fechaEntregaEstimada()))
                .pie(Ui.primario("Programar entrega", VaadinIcon.CALENDAR_CLOCK, e -> programar(p))));
        porProgramar.setEmptyStateText("No hay pedidos listos esperando programación.");

        pestanas.setSizeFull();
        pestanas.add("Seguimiento", vistaSeguimiento);
        pestanas.add("Agenda semanal", vistaSemana);
        pestanas.add("Por programar", porProgramar);

        add(Ui.encabezado("Despacho", Ui.secundario("Actualizar", VaadinIcon.REFRESH, e -> refrescar())),
                Ui.ayuda("Delivery propio, envíos nacionales y retiro en oficina. La hora de salida y de entrega la pone "
                        + "el sistema; un pedido se entrega solo con el saldo en cero."),
                pestanas);
    }

    /** /despachos?vista=SIN_RECOGER abre esa vista (lo usan los recordatorios). */
    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        event.getLocation().getQueryParameters().getSingleParameter("vista").ifPresent(v -> {
            try {
                vista = Despachos.Vista.valueOf(v);
            } catch (IllegalArgumentException ignorado) {
                vista = Despachos.Vista.EN_ESPERA;
            }
        });
        refrescar();
    }

    private void columnas(Grid<DespachoResponse> g) {
        g.addComponentColumn(d -> PedidoDetalleView.enlace(d.idPedido(), d.nroHoja())).setHeader("Pedido").setWidth("150px").setFlexGrow(0);
        // el telefono a la vista: quien entrega lo necesita sin pasar el mouse
        g.addColumn(d -> d.nombreCliente() + (d.telefonoCliente() == null ? "" : " · Tel. " + d.telefonoCliente()))
                .setHeader("Cliente").setFlexGrow(2).setWidth("140px");
        var entrega = g.addColumn(DespachosView::entrega).setHeader("Entrega").setFlexGrow(2).setWidth("140px");
        g.addColumn(d -> d.diaSemana().substring(0, 3) + " " + CORTA.format(d.fechaProgramada()
                        .atZoneSameInstant(TiempoConfig.ZONA_BOLIVIA)))
                .setHeader("Programado").setAutoWidth(true).setFlexGrow(0);
        g.addComponentColumn(DespachosView::estado).setHeader("Estado").setAutoWidth(true).setFlexGrow(0);
        g.addComponentColumn(DespachosView::seguimientoCelda).setHeader("Seguimiento").setFlexGrow(3).setWidth("170px");
        var saldo = g.addComponentColumn(d -> saldo(d.saldoPendientePedido())).setHeader("Saldo").setAutoWidth(true).setFlexGrow(0);
        Ui.anchoAcciones(g.addComponentColumn(d -> Ui.acciones(acciones(d))).setHeader("Acciones"), 4);
        Ui.lista(g).setSizeFull();
        Responsivo.soloPc(entrega, saldo);
        Responsivo.tarjetas(g, d -> new Tarjeta(d.nroHoja() + " · " + d.nombreCliente())
                .subtitulo(d.diaSemana() + " " + Formatos.fechaHora(d.fechaProgramada()))
                .etiquetas(estado(d), saldo(d.saldoPendientePedido()))
                .dato("Teléfono", d.telefonoCliente() == null ? null
                        : new Anchor("tel:" + d.telefonoCliente().replaceAll("[^0-9+]", ""), d.telefonoCliente()))
                .dato("Entrega", entrega(d))
                .dato("Seguimiento", d.estadoDespacho() == EstadoDespacho.PROGRAMADO ? null : seguimientoTexto(d))
                .nota(d.observacionesFinales() == null ? null : "Observaciones: " + d.observacionesFinales())
                .acciones(acciones(d)));
        g.setTooltipGenerator(d -> d.observacionesFinales() == null ? null : "Observaciones: " + d.observacionesFinales());
    }

    private static String entrega(DespachoResponse d) {
        if (d.tipoEntrega() == TipoEntrega.RETIRO_ALMACEN) {
            return "Retiro en oficina";
        }
        return d.tipoEntrega().getValorBd() + (d.empresaTransporte() == null ? "" : " (" + d.empresaTransporte() + ")")
                + " · " + d.ciudadDestino() + (d.direccionDestino() == null ? "" : ", " + d.direccionDestino());
    }

    private static Component estado(DespachoResponse d) {
        Div celda = new Div(Estados.despacho(d.estadoDespacho()));
        celda.addClassName("celda-apilada");
        if (d.conRetraso()) {
            celda.add(Ui.etiqueta("Retraso · " + d.diasDeRetraso() + (d.diasDeRetraso() == 1 ? " día" : " días"), Ui.Tono.ERROR));
        }
        return celda;
    }

    /** En la tabla: quien (repartidor, guia o quien recibio) arriba y el tiempo abajo, en gris. */
    private static Component seguimientoCelda(DespachoResponse d) {
        Div celda = new Div();
        celda.addClassName("celda-apilada");
        if (d.entregado()) {
            celda.add(new Span("Recibió " + (d.recibidoPor() == null ? "—" : d.recibidoPor())),
                    secundario(Formatos.fechaHora(d.fechaEntregado())
                            + (d.minutosEnRuta() == null ? "" : " · " + Formatos.duracionMinutos(d.minutosEnRuta()) + " en ruta")));
        } else if (d.enRuta()) {
            celda.add(new Span(d.nroGuia() != null ? "Guía " + d.nroGuia() : d.repartidor()),
                    secundario("Salió " + Formatos.fechaHora(d.fechaSalida()) + " · "
                            + Formatos.duracionMinutos(d.minutosEnRuta()) + " en ruta"));
        } else {
            celda.add(secundario(seguimientoTexto(d)));
        }
        return celda;
    }

    private static Span secundario(String texto) {
        Span s = new Span(texto);
        s.addClassName("texto-ayuda");
        return s;
    }

    /** Lo que pasa con la entrega: repartidor o guia y tiempo en ruta; o quien recibio. */
    private static String seguimientoTexto(DespachoResponse d) {
        if (d.entregado()) {
            return "Recibió " + (d.recibidoPor() == null ? "—" : d.recibidoPor()) + " · " + Formatos.fechaHora(d.fechaEntregado())
                    + (d.minutosEnRuta() == null ? "" : " · " + Formatos.duracionMinutos(d.minutosEnRuta()) + " en ruta");
        }
        if (d.enRuta()) {
            String quien = d.nroGuia() != null ? "Guía " + d.nroGuia() : d.repartidor();
            return quien + " · salió " + Formatos.fechaHora(d.fechaSalida()) + " · "
                    + Formatos.duracionMinutos(d.minutosEnRuta()) + " en ruta";
        }
        if (d.tipoEntrega() == TipoEntrega.RETIRO_ALMACEN) {
            return "Esperando que el cliente lo recoja";
        }
        return d.estadoDespacho() == EstadoDespacho.OBSERVADO ? "Observado: reprogramar" : "Aún no sale";
    }

    private static Span saldo(BigDecimal saldo) {
        return saldo == null || saldo.signum() == 0 ? Ui.etiqueta("Pagado", Ui.Tono.EXITO)
                : Ui.etiqueta("Debe " + Formatos.bs(saldo), Ui.Tono.ERROR);
    }

    private void moverSemana(int semanas) {
        lunes = lunes.plusWeeks(semanas);
        refrescar();
    }

    private void refrescar() {
        Despachos.Conteo c = despachos.conteo();
        botonesVista.forEach((v, b) -> {
            long n = c.de(v);
            b.setText(v.titulo() + " · " + n);
            b.removeThemeVariants(ButtonVariant.LUMO_PRIMARY, ButtonVariant.LUMO_ERROR);
            if (v == vista) {
                b.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
            } else if (v == Despachos.Vista.CON_RETRASO && n > 0) {
                b.addThemeVariants(ButtonVariant.LUMO_ERROR);
            }
            b.getElement().setAttribute("aria-pressed", String.valueOf(v == vista));
        });
        ayudaVista.setText(vista.ayuda() + ".");
        seguimiento.setItems(despachos.seguimiento(vista, busqueda.getValue()));
        seguimiento.setEmptyStateText(switch (vista) {
            case EN_ESPERA -> "No hay entregas esperando salir.";
            case SIN_RECOGER -> "No hay pedidos esperando que el cliente los recoja.";
            case EN_RUTA -> "No hay deliverys en ruta.";
            case ENVIOS_NACIONALES -> "No hay envíos nacionales en curso.";
            case CON_RETRASO -> "Ninguna entrega va con retraso.";
            case ENTREGADOS -> "No hay entregas en los últimos 60 días.";
        });

        LocalDate domingo = lunes.plusDays(6);
        semana.setText("Semana del " + Formatos.fecha(lunes) + " al " + Formatos.fecha(domingo));
        agenda.setItems(despachos.agenda(lunes, domingo));

        List<PedidoResumenResponse> listos = new ArrayList<>(pedidos.buscar(EstadoPedido.LISTO_PARA_DESPACHO, null, false,
                PageRequest.of(0, 200)).getContent());
        // Rendimiento: una sola consulta (antes: una por pedido listo)
        java.util.Set<Integer> conDespacho = despachos.conDespacho(listos.stream().map(PedidoResumenResponse::idPedido).toList());
        listos.removeIf(p -> conDespacho.contains(p.idPedido()));
        porProgramar.setItems(listos);
        pestanas.getTabAt(2).setLabel("Por programar (" + listos.size() + ")");
    }

    private List<Accion> acciones(DespachoResponse d) {
        List<Accion> botones = new ArrayList<>();
        EstadoDespacho e = d.estadoDespacho();
        if (e.puedePasarA(EstadoDespacho.EN_TRANSITO) && d.tipoEntrega() != TipoEntrega.RETIRO_ALMACEN) {
            botones.add(Accion.de(VaadinIcon.TRUCK, d.tipoEntrega() == TipoEntrega.ENVIO_NACIONAL
                    ? "Salió: entregado al transporte" : "Salió con el repartidor", () -> salir(d)));
        }
        if (e.puedePasarA(EstadoDespacho.ENTREGADO)) {
            botones.add(Accion.de(VaadinIcon.CHECK_CIRCLE, d.tipoEntrega() == TipoEntrega.RETIRO_ALMACEN
                    ? "El cliente lo recogió" : "Confirmar entrega", () -> confirmar(d)).exito());
        }
        if (e.puedePasarA(EstadoDespacho.OBSERVADO)) {
            botones.add(Accion.de(VaadinIcon.WARNING, "Observado: no se pudo entregar", () -> observar(d)).peligro());
        }
        if (e == EstadoDespacho.PROGRAMADO || e == EstadoDespacho.OBSERVADO) {
            botones.add(Accion.de(VaadinIcon.CALENDAR, "Reprogramar", () -> reprogramar(d)));
        }
        if (d.entregado() && d.nroConstancia() != null) {
            botones.add(Accion.de(VaadinIcon.FILE_TEXT_O, "Constancia de entrega", () -> ConstanciaDialogo.abrir(despachos, d)));
        }
        return botones;
    }

    // ------------------------------------------------------------------ dialogos

    private DateTimePicker cuando(String etiqueta, OffsetDateTime inicial) {
        DateTimePicker p = new DateTimePicker(etiqueta);
        p.setDatePickerI18n(Ui.fecha("").getI18n());
        p.setStep(java.time.Duration.ofMinutes(30));
        LocalDateTime ahora = LocalDateTime.now(reloj);
        p.setMin(ahora);
        p.setValue(inicial != null ? inicial.atZoneSameInstant(TiempoConfig.ZONA_BOLIVIA).toLocalDateTime()
                : ahora.toLocalDate().plusDays(1).atTime(10, 0));
        p.setRequiredIndicatorVisible(true);
        return p;
    }

    private static OffsetDateTime enBolivia(LocalDateTime t) {
        return ZonedDateTime.of(t, TiempoConfig.ZONA_BOLIVIA).toOffsetDateTime();
    }

    private void programar(PedidoResumenResponse p) {
        Select<TipoEntrega> tipo = new Select<>();
        tipo.setLabel("Tipo de entrega");
        tipo.setItems(TipoEntrega.values());
        tipo.setItemLabelGenerator(t -> t == TipoEntrega.RETIRO_ALMACEN ? "Retiro en oficina" : t.getValorBd());
        tipo.setValue(TipoEntrega.DELIVERY_LOCAL);
        TextField empresa = new TextField("Empresa de transporte");
        var ciudad = Selectores.ciudad("Ciudad de destino");
        ciudad.setValue(clientes.buscarPorId(p.idCliente()).ciudad());
        TextField direccion = new TextField("Dirección");
        DateTimePicker fecha = cuando("Fecha y hora", null);
        Runnable segunTipo = () -> {
            empresa.setVisible(tipo.getValue() == TipoEntrega.ENVIO_NACIONAL);
            empresa.setRequiredIndicatorVisible(tipo.getValue() == TipoEntrega.ENVIO_NACIONAL);
            direccion.setRequiredIndicatorVisible(tipo.getValue() != TipoEntrega.RETIRO_ALMACEN);
            direccion.setHelperText(tipo.getValue() == TipoEntrega.RETIRO_ALMACEN ? "Vacía = lo recoge en la oficina" : null);
            fecha.setLabel(tipo.getValue() == TipoEntrega.RETIRO_ALMACEN ? "Lo recoge desde" : "Fecha y hora");
        };
        tipo.addValueChangeListener(e -> segunTipo.run());
        segunTipo.run();

        FormLayout form = Ui.columnas(new FormLayout(tipo, fecha, ciudad, empresa, direccion), 2);
        form.setColspan(direccion, 2);
        VerticalLayout contenido = new VerticalLayout(form);
        contenido.setPadding(false);
        if (p.saldoPendiente().signum() > 0) {
            contenido.addComponentAsFirst(Ui.caja("El pedido debe " + Formatos.bs(p.saldoPendiente())
                    + ": se puede programar, pero no se entregará hasta cobrarlo.", Ui.Tono.ALERTA));
        }
        Ui.dialogo("Programar entrega · " + p.nroHoja(), contenido, "Programar", () -> {
            ciudad.setInvalid(ciudad.getValue() == null || ciudad.getValue().isBlank());
            fecha.setInvalid(fecha.getValue() == null);
            if (ciudad.isInvalid() || fecha.isInvalid()) {
                throw Ui.incompleto();
            }
            DespachoResponse d = despachos.programar(new ProgramarDespachoRequest(p.idPedido(), usuarioActual.idUsuario(),
                    tipo.getValue(), empresa.getValue().isBlank() ? null : empresa.getValue().trim(), ciudad.getValue(),
                    direccion.getValue().isBlank() ? null : direccion.getValue().trim(), enBolivia(fecha.getValue())));
            Ui.exito("Entrega programada: " + d.diaSemana() + " " + Formatos.fechaHora(d.fechaProgramada()));
            refrescar();
        });
    }

    private ComboBox<String> repartidor(String etiqueta) {
        ComboBox<String> c = new ComboBox<>(etiqueta);
        c.setItems(despachos.repartidores());
        c.setAllowCustomValue(true);
        c.addCustomValueSetListener(e -> c.setValue(e.getDetail()));
        c.setPlaceholder("Elige o escribe el nombre");
        c.setWidthFull();
        return c;
    }

    private void salir(DespachoResponse d) {
        boolean nacional = d.tipoEntrega() == TipoEntrega.ENVIO_NACIONAL;
        ComboBox<String> quien = repartidor(nacional ? "Quién lo lleva a la terminal (opcional)" : "Repartidor");
        quien.setRequiredIndicatorVisible(!nacional);
        TextField guia = new TextField("Número de guía");
        guia.setVisible(nacional);
        guia.setRequiredIndicatorVisible(nacional);
        guia.setHelperText(nacional ? "El que da " + d.empresaTransporte() + " al recibir el paquete" : null);
        guia.setWidthFull();
        VerticalLayout contenido = new VerticalLayout(
                Ui.ayuda("Sale el pedido de " + d.nombreCliente() + " (" + entrega(d) + "). La hora de salida la pone el sistema."),
                guia, quien);
        contenido.setPadding(false);
        Ui.dialogo((nacional ? "Entregado al transporte · " : "Salió con el repartidor · ") + d.nroHoja(), contenido,
                "Registrar salida", () -> {
                    String nombre = quien.getValue() == null || quien.getValue().isBlank() ? null : quien.getValue().trim();
                    quien.setInvalid(!nacional && nombre == null);
                    guia.setInvalid(nacional && guia.getValue().isBlank());
                    if (quien.isInvalid() || guia.isInvalid()) {
                        throw Ui.incompleto();
                    }
                    DespachoResponse r = despachos.marcarEnTransito(new Despachos.Salir(d.idAgenda(), nombre,
                            guia.getValue().isBlank() ? null : guia.getValue().trim()));
                    Ui.exito("Pedido " + r.nroHoja() + " en ruta desde las " + Formatos.fechaHora(r.fechaSalida()));
                    refrescar();
                });
    }

    private void reprogramar(DespachoResponse d) {
        DateTimePicker fecha = cuando("Nueva fecha y hora", d.fechaProgramada());
        TextField motivo = new TextField("Motivo");
        motivo.setWidthFull();
        Ui.dialogo("Reprogramar · " + d.nroHoja(), new VerticalLayout(fecha, motivo), "Reprogramar", () -> {
            if (fecha.getValue() == null) {
                fecha.setInvalid(true);
                throw Ui.incompleto();
            }
            DespachoResponse r = despachos.reprogramar(d.idAgenda(), enBolivia(fecha.getValue()),
                    motivo.getValue().isBlank() ? null : motivo.getValue().trim());
            Ui.exito("Reprogramado para el " + r.diaSemana() + " " + Formatos.fechaHora(r.fechaProgramada()));
            refrescar();
        });
    }

    private void observar(DespachoResponse d) {
        TextArea motivo = new TextArea("¿Qué pasó?");
        motivo.setWidthFull();
        motivo.setPlaceholder("Ej.: el cliente no estaba, dirección incorrecta…");
        motivo.setRequiredIndicatorVisible(true);
        Ui.dialogo("Entrega observada · " + d.nroHoja(), motivo, "Registrar", () -> {
            if (motivo.getValue().isBlank()) {
                motivo.setInvalid(true);
                throw Ui.incompleto();
            }
            despachos.marcarObservado(d.idAgenda(), motivo.getValue().trim());
            Ui.exito("Despacho observado: reprográmalo cuando se resuelva");
            refrescar();
        });
    }

    private void confirmar(DespachoResponse d) {
        boolean nacional = d.tipoEntrega() == TipoEntrega.ENVIO_NACIONAL;
        boolean retiro = d.tipoEntrega() == TipoEntrega.RETIRO_ALMACEN;
        TextField recibe = new TextField(retiro ? "Quién lo recoge" : nacional ? "Quién lo recibió (opcional)" : "Quién lo recibió");
        recibe.setRequiredIndicatorVisible(!nacional);
        recibe.setWidthFull();
        TextField documento = new TextField("Carnet o documento (opcional)");
        documento.setWidthFull();
        TextArea obs = new TextArea("Observaciones (opcional)");
        obs.setWidthFull();
        VerticalLayout contenido = new VerticalLayout(recibe, documento, obs,
                Ui.ayuda("La hora de entrega la pone el sistema. Al confirmar se genera la constancia de entrega para imprimir y firmar."));
        contenido.setPadding(false);
        if (d.saldoPendientePedido() != null && d.saldoPendientePedido().signum() > 0) {
            contenido.addComponentAsFirst(Ui.caja("¡Atención! El pedido debe " + Formatos.bs(d.saldoPendientePedido())
                    + ". No se puede entregar hasta que Ventas registre el pago del saldo.", Ui.Tono.ERROR));
        }
        Ui.dialogo((retiro ? "Recojo en oficina · " : "Confirmar entrega · ") + d.nroHoja(), contenido, "Confirmar entrega", () -> {
            recibe.setInvalid(!nacional && recibe.getValue().isBlank());
            if (recibe.isInvalid()) {
                throw Ui.incompleto();
            }
            DespachoResponse r = despachos.confirmarEntrega(new Despachos.Entregar(d.idAgenda(),
                    recibe.getValue().isBlank() ? null : recibe.getValue().trim(),
                    documento.getValue().isBlank() ? null : documento.getValue().trim(),
                    obs.getValue().isBlank() ? null : obs.getValue().trim()), usuarioActual.idUsuario());
            Ui.exito("Pedido " + r.nroHoja() + " entregado · constancia " + r.nroConstancia());
            refrescar();
            ConstanciaDialogo.abrir(despachos, r);
        });
    }
}
