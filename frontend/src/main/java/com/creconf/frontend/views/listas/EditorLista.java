package com.creconf.frontend.views.listas;

import com.creconf.backend.dto.Archivos;
import com.creconf.backend.dto.Listas;
import com.creconf.backend.entity.MoldeLista;
import com.creconf.backend.service.ListaConfirmadaService;
import com.creconf.frontend.views.Formatos;
import com.creconf.frontend.views.comunes.Ui;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.tabs.Tab;
import com.vaadin.flow.component.tabs.TabSheet;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.component.textfield.TextFieldVariant;
import com.vaadin.flow.component.upload.Upload;
import com.vaadin.flow.component.upload.receivers.MemoryBuffer;
import com.vaadin.flow.data.value.ValueChangeMode;
import com.vaadin.flow.dom.Element;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.*;

/**
 * Dialogo para cargar (o corregir) la lista confirmada de un pedido: por molde (Hombre, Mujer,
 * Niño) una tabla con las tallas en filas y los tipos de prenda en columnas. Los totales por
 * talla, por tipo, por molde y el general se calculan al escribir, y se avisa si no cuadra con
 * las prendas del pedido (el servicio no deja confirmar si no cuadra).
 */
final class EditorLista {

    private static final int MAX_MB = 5;

    private final ListaConfirmadaService listas;
    private final Listas.PedidoLista pedido;
    private final Listas.Lista anterior;           // null = primera version
    private final Integer idUsuario;
    private final Runnable alGuardar;

    private final List<Listas.TipoPrenda> tipos = new ArrayList<>();
    /** Filas (tallas) de cada molde: las visibles del catalogo y, al corregir, las que usaba la version anterior. */
    private final Map<MoldeLista, List<String>> filas = new EnumMap<>(MoldeLista.class);
    private final Map<String, Integer> cantidades = new HashMap<>();
    private final Map<String, String> observaciones = new HashMap<>();

    private final TabSheet moldes = new TabSheet();
    private final Map<MoldeLista, Tab> pestanas = new EnumMap<>(MoldeLista.class);
    private final Map<MoldeLista, Div> tablas = new EnumMap<>(MoldeLista.class);
    private final Map<String, Span> totalesFila = new HashMap<>();      // molde|talla
    private final Map<String, Span> totalesColumna = new HashMap<>();   // molde|idTipo
    private final Map<MoldeLista, Span> totalesMolde = new EnumMap<>(MoldeLista.class);
    private final Span estado = new Span();
    private final Span porTipo = new Span();
    private Archivos.Subido respaldo;

    private EditorLista(ListaConfirmadaService listas, Listas.PedidoLista pedido, Listas.Lista anterior, Integer idUsuario,
                        Runnable alGuardar) {
        this.listas = listas;
        this.pedido = pedido;
        this.anterior = anterior;
        this.idUsuario = idUsuario;
        this.alGuardar = alGuardar;
        tipos.addAll(listas.tiposDePrenda());
        if (anterior != null) {
            anterior.tipos().stream().filter(t -> tipos.stream().noneMatch(x -> x.idTipoPrenda().equals(t.idTipoPrenda())))
                    .forEach(tipos::add);
            anterior.celdas().forEach(c -> cantidades.put(clave(c.molde(), c.talla(), c.idTipoPrenda()), c.cantidad()));
            anterior.observaciones().forEach(o -> observaciones.put(clave(o.molde(), o.talla()), o.texto()));
        }
        calcularFilas();
    }

    /**
     * Tallas de cada molde: las visibles del catalogo, en su orden. Al corregir se suman las que la
     * version anterior uso aunque ahora esten ocultas o se hayan renombrado (para no perder cantidades).
     */
    private void calcularFilas() {
        List<Listas.Talla> visibles = listas.tallas(false);
        for (MoldeLista m : MoldeLista.values()) {
            List<String> catalogo = visibles.stream().filter(t -> t.molde() == m).map(Listas.Talla::nombre).toList();
            List<String> f = new ArrayList<>();
            if (anterior == null) {
                f.addAll(catalogo);
            } else {
                for (String talla : listas.tallas(true).stream().filter(t -> t.molde() == m).map(Listas.Talla::nombre).toList()) {
                    if (catalogo.contains(talla) || usada(m, talla)) {
                        f.add(talla);
                    }
                }
                anterior.tallasDe(m).stream().filter(t -> !f.contains(t) && usada(m, t)).forEach(f::add);
            }
            filas.put(m, f);
        }
    }

    private boolean usada(MoldeLista m, String talla) {
        return cantidades.keySet().stream().anyMatch(k -> k.startsWith(m.name() + "|" + talla + "|"))
                || observaciones.containsKey(clave(m, talla));
    }

    /** Abre el editor. anterior = la version vigente si se va a corregir (se parte de ella). */
    static void abrir(ListaConfirmadaService listas, Listas.PedidoLista pedido, Listas.Lista anterior, Integer idUsuario,
                      Runnable alGuardar) {
        new EditorLista(listas, pedido, anterior, idUsuario, alGuardar).mostrar();
    }

    private void mostrar() {
        TextField tela = new TextField("Tela");
        tela.setPlaceholder("Ej.: Dry fit, Lycra…");
        tela.setMaxLength(150);
        TextField modelo = new TextField("Modelo");
        modelo.setMaxLength(150);
        TextArea general = new TextArea("Observación general");
        general.setPlaceholder("Lo que vale para todo el pedido (cuello, sublimado, números…)");
        if (anterior != null) {
            tela.setValue(Objects.toString(anterior.tela(), ""));
            modelo.setValue(Objects.toString(anterior.modelo(), ""));
            general.setValue(Objects.toString(anterior.observacionGeneral(), ""));
        } else if (pedido.modeloSugerido() != null) {
            modelo.setValue(pedido.modeloSugerido());
        }
        FormLayout datos = Ui.columnas(new FormLayout(tela, modelo, general), 3);
        datos.setColspan(general, 1);

        for (MoldeLista m : MoldeLista.values()) {
            Div tabla = new Div();
            tabla.addClassName("tabla-tallas-marco");
            tablas.put(m, tabla);
            pestanas.put(m, moldes.add(m.getValorBd(), tabla));
        }
        moldes.setWidthFull();
        dibujarTablas();

        Button nuevoTipo = Ui.secundario("Tipo de prenda", VaadinIcon.PLUS, e -> agregarTipo());
        Button nuevaTalla = Ui.secundario("Talla", VaadinIcon.PLUS, e -> agregarTalla());
        nuevaTalla.setTooltipText("Agregar una talla al molde que estás viendo (p. ej. «1» en Niño o «5XL»)");
        nuevoTipo.setTooltipText("Agregar una columna (p. ej. «Solo short»)");

        estado.addClassName("lista-estado");
        porTipo.addClassName("texto-ayuda");
        Div resumen = new Div(estado, porTipo);
        resumen.addClassName("lista-resumen");

        MemoryBuffer buffer = new MemoryBuffer();
        Upload subir = new Upload(buffer);
        subir.setAcceptedFileTypes(".xlsx", ".xls", ".ods", ".csv");
        subir.setMaxFiles(1);
        subir.setMaxFileSize(MAX_MB * 1024 * 1024);
        subir.setDropAllowed(true);
        subir.setUploadButton(new Button("Adjuntar Excel…"));
        subir.addSucceededListener(e -> {
            try {
                respaldo = new Archivos.Subido(e.getFileName(), e.getMIMEType(), buffer.getInputStream().readAllBytes());
            } catch (IOException ex) {
                throw new UncheckedIOException(ex);
            }
        });
        subir.addFileRemovedListener(e -> respaldo = null);
        subir.addFileRejectedListener(e -> Ui.aviso(e.getErrorMessage()));
        Span ayudaExcel = new Span(anterior != null && anterior.nombreRespaldo() != null
                ? "Respaldo actual: " + anterior.nombreRespaldo() + ". Si no adjuntas otro, se conserva."
                : "Opcional: el Excel con nombres y números (solo se guarda, no se procesa). Hasta " + MAX_MB + " MB.");
        ayudaExcel.addClassName("texto-ayuda");

        VerticalLayout contenido = new VerticalLayout(
                Ui.ayuda(pedido.cliente() + " · " + pedido.linea() + " · entrega " + Formatos.fecha(pedido.fechaEntrega())
                        + ". Escribe cuántas prendas de cada tipo van en cada talla; las tallas vacías no se imprimen."),
                datos, Ui.filaCampos(nuevoTipo, nuevaTalla), moldes, resumen, subir, ayudaExcel);
        contenido.setPadding(false);

        TextArea motivo = new TextArea("¿Qué se corrigió?");
        if (anterior != null) {
            motivo.setRequiredIndicatorVisible(true);
            motivo.setWidthFull();
            motivo.setPlaceholder("Ej.: el cliente cambió 2 poleras M por L");
            contenido.add(motivo);
        }
        actualizarTotales();

        String titulo = (anterior == null ? "Cargar lista · " : "Corregir lista (v" + (anterior.version() + 1) + ") · ")
                + pedido.nroHoja();
        Ui.dialogo(titulo, contenido, anterior == null ? "Confirmar lista" : "Guardar corrección", () -> {
            if (anterior != null && motivo.getValue().isBlank()) {
                motivo.setInvalid(true);
                motivo.setErrorMessage("Escribe qué se corrigió");
                throw Ui.incompleto();
            }
            List<Listas.Celda> celdas = new ArrayList<>();
            cantidades.forEach((k, v) -> {
                if (v != null && v != 0) {
                    String[] p = k.split("\\|");
                    celdas.add(new Listas.Celda(MoldeLista.valueOf(p[0]), p[1], Integer.valueOf(p[2]), v));
                }
            });
            List<Listas.Observacion> obs = new ArrayList<>();
            observaciones.forEach((k, v) -> {
                String[] p = k.split("\\|");
                obs.add(new Listas.Observacion(MoldeLista.valueOf(p[0]), p[1], v));
            });
            Listas.Lista l = listas.confirmar(new Listas.Confirmar(pedido.idPedido(), tela.getValue(), modelo.getValue(),
                    general.getValue(), anterior == null ? null : motivo.getValue(), celdas, obs), respaldo, idUsuario);
            Ui.exito((anterior == null ? "Lista confirmada · hoja de trabajo " : "Corrección guardada (v" + l.version() + ") · ")
                    + l.nroHojaTrabajo());
            alGuardar.run();
        }).addClassName("dialogo-muy-ancho");
    }

    // ------------------------------------------------------------------ tablas

    private void dibujarTablas() {
        totalesFila.clear();
        totalesColumna.clear();
        for (MoldeLista m : MoldeLista.values()) {
            Div marco = tablas.get(m);
            marco.removeAll();
            marco.getElement().removeAllChildren();
            Element tabla = new Element("table");
            tabla.getClassList().add("tabla-tallas");
            tabla.getClassList().add("editable");
            Element cab = new Element("tr");
            cab.appendChild(texto("th", "Talla"));
            tipos.forEach(t -> cab.appendChild(texto("th", t.nombre())));
            cab.appendChild(texto("th", "Total"));
            cab.appendChild(texto("th", "Observación"));
            tabla.appendChild(new Element("thead").appendChild(cab));

            Element cuerpo = new Element("tbody");
            for (String talla : filas.get(m)) {
                Element tr = new Element("tr");
                tr.appendChild(texto("td", talla).setAttribute("class", "talla"));
                for (Listas.TipoPrenda t : tipos) {
                    String k = clave(m, talla, t.idTipoPrenda());
                    IntegerField f = new IntegerField();
                    f.setMin(0);
                    f.setMax(9999);
                    f.setAriaLabel(t.nombre() + " " + m.getValorBd() + " talla " + talla);
                    f.addThemeVariants(TextFieldVariant.LUMO_SMALL, TextFieldVariant.LUMO_ALIGN_CENTER);
                    f.addClassName("celda-cantidad");
                    f.setValue(cantidades.get(k));
                    f.setValueChangeMode(ValueChangeMode.LAZY);
                    f.addValueChangeListener(e -> {
                        Integer v = e.getValue();
                        if (v == null || v <= 0) {
                            cantidades.remove(k);
                        } else {
                            cantidades.put(k, v);
                        }
                        actualizarTotales();
                    });
                    Element td = new Element("td");
                    td.appendChild(f.getElement());
                    tr.appendChild(td);
                }
                Span total = new Span();
                totalesFila.put(clave(m, talla), total);
                Element tdTotal = new Element("td").setAttribute("class", "numero total");
                tdTotal.appendChild(total.getElement());
                tr.appendChild(tdTotal);

                TextField obs = new TextField();
                obs.setAriaLabel("Observación " + m.getValorBd() + " talla " + talla);
                obs.addThemeVariants(TextFieldVariant.LUMO_SMALL);
                obs.addClassName("celda-observacion");
                obs.setValue(observaciones.getOrDefault(clave(m, talla), ""));
                obs.addValueChangeListener(e -> {
                    if (e.getValue().isBlank()) {
                        observaciones.remove(clave(m, talla));
                    } else {
                        observaciones.put(clave(m, talla), e.getValue().trim());
                    }
                });
                Element tdObs = new Element("td").setAttribute("class", "obs");
                tdObs.appendChild(obs.getElement());
                tr.appendChild(tdObs);
                cuerpo.appendChild(tr);
            }
            Element pie = new Element("tr");
            pie.getClassList().add("fila-total");
            pie.appendChild(texto("td", "Total").setAttribute("class", "talla"));
            for (Listas.TipoPrenda t : tipos) {
                Span s = new Span();
                totalesColumna.put(m + "|" + t.idTipoPrenda(), s);
                Element td = new Element("td").setAttribute("class", "numero");
                td.appendChild(s.getElement());
                pie.appendChild(td);
            }
            Span tm = new Span();
            totalesMolde.put(m, tm);
            Element tdTm = new Element("td").setAttribute("class", "numero total");
            tdTm.appendChild(tm.getElement());
            pie.appendChild(tdTm);
            pie.appendChild(new Element("td"));
            cuerpo.appendChild(pie);
            tabla.appendChild(cuerpo);
            marco.getElement().appendChild(tabla);
        }
    }

    private void actualizarTotales() {
        int general = 0;
        for (MoldeLista m : MoldeLista.values()) {
            int molde = 0;
            for (String talla : filas.get(m)) {
                int fila = 0;
                for (Listas.TipoPrenda t : tipos) {
                    fila += cantidades.getOrDefault(clave(m, talla, t.idTipoPrenda()), 0);
                }
                Span s = totalesFila.get(clave(m, talla));
                if (s != null) {
                    s.setText(fila == 0 ? "" : String.valueOf(fila));
                }
                molde += fila;
            }
            for (Listas.TipoPrenda t : tipos) {
                int col = filas.get(m).stream().mapToInt(ta -> cantidades.getOrDefault(clave(m, ta, t.idTipoPrenda()), 0)).sum();
                Span s = totalesColumna.get(m + "|" + t.idTipoPrenda());
                if (s != null) {
                    s.setText(col == 0 ? "" : String.valueOf(col));
                }
            }
            totalesMolde.get(m).setText(String.valueOf(molde));
            pestanas.get(m).setLabel(m.getValorBd() + (molde == 0 ? "" : " (" + molde + ")"));
            general += molde;
        }
        int falta = pedido.prendas() - general;
        estado.setText(falta == 0 ? "✓ Cuadra: " + general + " de " + pedido.prendas() + " prendas"
                : "Suma " + general + " de " + pedido.prendas() + " prendas · "
                + (falta > 0 ? "faltan " + falta : "sobran " + (-falta)));
        estado.setClassName("cuadra", falta == 0);
        estado.setClassName("no-cuadra", falta != 0);
        StringBuilder sb = new StringBuilder();
        for (Listas.TipoPrenda t : tipos) {
            int n = cantidades.entrySet().stream().filter(e -> e.getKey().endsWith("|" + t.idTipoPrenda()))
                    .mapToInt(Map.Entry::getValue).sum();
            if (n > 0) {
                sb.append(sb.isEmpty() ? "" : " · ").append(t.nombre()).append(": ").append(n);
            }
        }
        porTipo.setText(sb.toString());
    }

    private void agregarTipo() {
        TextField nombre = new TextField("Nombre del tipo de prenda");
        nombre.setPlaceholder("Ej.: Solo short");
        nombre.setMaxLength(60);
        nombre.setWidthFull();
        Ui.dialogo("Nuevo tipo de prenda", nombre, "Agregar", () -> {
            if (nombre.getValue().isBlank()) {
                nombre.setInvalid(true);
                throw Ui.incompleto();
            }
            tipos.add(listas.agregarTipoDePrenda(nombre.getValue()));
            dibujarTablas();
            actualizarTotales();
        }).addClassName("dialogo-angosto");
    }

    /** Agrega una talla al molde de la pestaña abierta (queda en el catalogo para las listas siguientes). */
    private void agregarTalla() {
        MoldeLista molde = MoldeLista.values()[Math.max(0, moldes.getSelectedIndex())];
        TextField nombre = new TextField("Nueva talla para " + molde.getValorBd());
        nombre.setPlaceholder(molde == MoldeLista.NINO ? "Ej.: 1, 3, 18" : "Ej.: 5XL");
        nombre.setMaxLength(10);
        nombre.setWidthFull();
        Ui.dialogo("Agregar talla · " + molde.getValorBd(), nombre, "Agregar", () -> {
            if (nombre.getValue().isBlank()) {
                nombre.setInvalid(true);
                throw Ui.incompleto();
            }
            Listas.Talla t = listas.agregarTalla(molde, nombre.getValue());
            filas.get(molde).add(t.nombre());
            dibujarTablas();
            actualizarTotales();
            Ui.exito("Talla " + t.nombre() + " agregada a " + molde.getValorBd());
        }).addClassName("dialogo-angosto");
    }

    private static Element texto(String etiqueta, String texto) {
        Element e = new Element(etiqueta);
        e.setText(texto);
        return e;
    }

    private static String clave(MoldeLista m, String talla, Integer idTipo) {
        return m.name() + "|" + talla + "|" + idTipo;
    }

    private static String clave(MoldeLista m, String talla) {
        return m.name() + "|" + talla;
    }
}
