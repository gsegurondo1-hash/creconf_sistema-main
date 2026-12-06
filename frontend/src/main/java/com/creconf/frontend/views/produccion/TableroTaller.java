package com.creconf.frontend.views.produccion;

import com.creconf.backend.dto.Taller;
import com.creconf.backend.service.EmpleadoService;
import com.creconf.backend.service.TallerService;
import com.creconf.frontend.views.Formatos;
import com.creconf.frontend.views.comunes.Ui;
import com.creconf.frontend.views.ventas.PedidoDetalleView;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H4;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.textfield.TextArea;

import java.math.BigDecimal;
import java.util.List;
import java.util.function.Function;

/**
 * Tablero del taller por areas (Fase 3.6): una columna por area con los pedidos que estan
 * adentro (y cuanto llevan contra la meta) y los que esperan entrar; a los costados los pedidos
 * por iniciar y los listos para bajar a Atencion al Cliente. Control de calidad registra aqui
 * la entrada y la salida de cada area (la hora la pone el sistema).
 */
class TableroTaller extends Div {

    private final TallerService taller;
    private final EmpleadoService empleados;
    private final Integer idUsuario;
    private final Function<Integer, Component> materialDelCorte;
    private final Runnable alCambiar;

    TableroTaller(TallerService taller, EmpleadoService empleados, Integer idUsuario,
                  Function<Integer, Component> materialDelCorte, Runnable alCambiar) {
        this.taller = taller;
        this.empleados = empleados;
        this.idUsuario = idUsuario;
        this.materialDelCorte = materialDelCorte;
        this.alCambiar = alCambiar;
        addClassName("tablero-taller");
    }

    /** Vuelve a leer el tablero. Devuelve cuantos pedidos siguen con el flujo anterior de 5 etapas. */
    long refrescar() {
        removeAll();
        Taller.Tablero t = taller.tablero();
        String primera = t.areas().isEmpty() ? "el taller" : t.areas().get(0).area();

        add(columna("Por iniciar", null, t.porIniciar().size(), t.porIniciar().stream()
                .map(p -> tarjeta(p, p.nota(), Ui.primario("Entrar a " + primera, VaadinIcon.SIGN_IN, e -> iniciar(p, primera))))
                .toList(), "Con lista confirmada; entran con al menos 50% pagado."));
        for (Taller.Columna c : t.areas()) {
            List<Component> tarjetas = new java.util.ArrayList<>();
            for (Taller.PedidoTaller p : c.adentro()) {
                Button pasar = Ui.primario(p.nota().startsWith("Sigue: ") ? "Pasar a " + p.nota().substring(7) : "Registrar salida",
                        VaadinIcon.ARROW_RIGHT, e -> salirOPasar(p, !p.nota().startsWith("Sigue: ")));
                Button salida = Ui.secundario("Solo salida", VaadinIcon.SIGN_OUT, e -> salirOPasar(p, true));
                tarjetas.add(tarjeta(p, p.nota(), p.nota().startsWith("Sigue: ") ? new Div(pasar, salida) : pasar));
            }
            for (Taller.PedidoTaller p : c.porEntrar()) {
                Div card = tarjeta(p, "Esperando entrar desde hace " + duracion(p.horas()),
                        Ui.secundario("Registrar entrada", VaadinIcon.SIGN_IN, e -> {
                            taller.entrar(p.idPedido(), idUsuario);
                            Ui.exito(p.nroHoja() + " entró a " + c.area());
                            alCambiar.run();
                        }));
                card.addClassName("esperando");
                tarjetas.add(card);
            }
            add(columna(c.area(), c.metaHoras(), c.adentro().size(), tarjetas, null));
        }
        add(columna("Listos para ATC", null, t.listosParaAtc().size(), t.listosParaAtc().stream()
                .map(p -> tarjeta(p, p.nota(), Ui.primario("Bajar a ATC", VaadinIcon.PACKAGE,
                        e -> BajadaDialogo.abrir(taller, empleados, p, idUsuario, alCambiar))))
                .toList(), "Pasaron por todas sus áreas: verificar que estén completos y bajarlos."));
        return t.flujoAnterior();
    }

    private Div columna(String titulo, BigDecimal meta, int cantidad, List<? extends Component> tarjetas, String ayuda) {
        H4 h = new H4(titulo);
        Span n = new Span(String.valueOf(cantidad));
        n.addClassName("columna-cantidad");
        Div cabecera = new Div(h, n);
        cabecera.addClassName("columna-cabecera");
        Div col = new Div(cabecera);
        col.addClassName("columna-taller");
        if (meta != null) {
            Span m = new Span("Meta " + duracion(meta));
            m.addClassName("texto-ayuda");
            col.add(m);
        }
        if (ayuda != null) {
            Span a = new Span(ayuda);
            a.addClassName("texto-ayuda");
            col.add(a);
        }
        if (tarjetas.isEmpty()) {
            Span vacio = new Span("Sin pedidos");
            vacio.addClassName("columna-vacia");
            col.add(vacio);
        }
        tarjetas.forEach(col::add);
        return col;
    }

    private Div tarjeta(Taller.PedidoTaller p, String nota, Component accion) {
        Div cab = new Div(PedidoDetalleView.enlace(p.idPedido(), p.nroHoja()));
        cab.addClassName("tarjeta-taller-cabecera");
        if (p.horas() != null && p.area() != null) {
            cab.add(Ui.etiqueta(duracion(p.horas()), p.demorado() ? Ui.Tono.ERROR : Ui.Tono.NEUTRO));
        }
        Span cliente = new Span(p.cliente());
        cliente.addClassName("tarjeta-taller-cliente");
        Span datos = new Span(p.prendas() + " prendas · entrega " + Formatos.fecha(p.fechaEntrega()));
        datos.addClassName("texto-ayuda");
        Div card = new Div(cab, cliente, datos);
        card.addClassName("tarjeta-taller");
        if (p.demorado()) {
            card.addClassName("demorado");
            Span d = new Span("Pasó la meta de " + duracion(p.metaHoras()));
            d.addClassName("texto-error");
            card.add(d);
        }
        if (nota != null) {
            Span s = new Span(nota);
            s.addClassName("texto-ayuda");
            card.add(s);
        }
        Div acciones = new Div(accion);
        acciones.addClassName("tarjeta-taller-acciones");
        card.add(acciones);
        return card;
    }

    /** Primera entrada: muestra el material que se descontara de la ficha tecnica y confirma. */
    private void iniciar(Taller.PedidoTaller p, String primera) {
        Div contenido = new Div(Ui.ayuda("Al entrar a " + primera + " el pedido pasa a «En Producción» y se descuenta del "
                + "inventario el material de su ficha técnica. La hora de entrada la registra el sistema."),
                materialDelCorte.apply(p.idPedido()));
        Ui.dialogo("Entrar al taller · " + p.nroHoja(), contenido, "Registrar entrada", () -> {
            taller.entrar(p.idPedido(), idUsuario);
            Ui.exito(p.nroHoja() + " entró a " + primera);
            alCambiar.run();
        });
    }

    /** Salida del area (con observacion opcional) y, si se pide, entrada a la siguiente en el mismo momento. */
    private void salirOPasar(Taller.PedidoTaller p, boolean soloSalida) {
        TextArea obs = new TextArea("Observación de control de calidad (opcional)");
        obs.setWidthFull();
        obs.setPlaceholder("Ej.: 2 prendas con hilo suelto, se corrigieron");
        String destino = soloSalida ? null : p.nota().substring(7);
        Ui.dialogo((soloSalida ? "Salida de " + p.area() : p.area() + " → " + destino) + " · " + p.nroHoja(), obs,
                soloSalida ? "Registrar salida" : "Pasar a " + destino, () -> {
                    if (soloSalida) {
                        taller.salir(p.idPedido(), obs.getValue(), idUsuario);
                        Ui.exito(p.nroHoja() + " salió de " + p.area());
                    } else {
                        taller.pasarASiguiente(p.idPedido(), obs.getValue(), idUsuario);
                        Ui.exito(p.nroHoja() + " pasó a " + destino);
                    }
                    alCambiar.run();
                }).addClassName("dialogo-angosto");
    }

    /** 3,5 -> "3 h 30 min"; 50 -> "2 d 2 h". */
    static String duracion(BigDecimal horas) {
        return Formatos.duracion(horas);
    }
}
