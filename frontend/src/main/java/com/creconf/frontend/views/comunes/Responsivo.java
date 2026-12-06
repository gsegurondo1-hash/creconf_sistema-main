package com.creconf.frontend.views.comunes;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.ComponentUtil;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridVariant;
import com.vaadin.flow.function.SerializableConsumer;
import com.vaadin.flow.function.SerializableFunction;
import com.vaadin.flow.server.VaadinSession;
import com.vaadin.flow.server.WebBrowser;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * Tamaño de la pantalla del usuario (celular, tablet o PC) y listas que se
 * adaptan a el. Casi todo lo responsivo se resuelve con CSS (styles.css); esto
 * es para lo que el servidor tiene que saber, como que columnas muestra una Grid.
 *
 * <pre>
 * Responsivo.tarjetas(grid, p -&gt; new Tarjeta(p.nroHoja()).dato("Total", Formatos.bs(p.total())));
 * Responsivo.soloPc(columnaAsesor);   // en la tablet no entra: se oculta
 * </pre>
 */
public final class Responsivo {

    /** Puntos de corte, iguales a los de styles.css: celular &lt; 600 px, tablet 600–1023 px, PC &gt;= 1024 px. */
    public static final int TABLET_DESDE = 600;
    public static final int PC_DESDE = 1024;

    public enum Tamano { CELULAR, TABLET, PC }

    private static final String EVENTO = "creconf-tamano";
    private static final String MARCA_TARJETA = "creconf-columna-tarjeta";
    private static final String MARCA_SOLO_PC = "creconf-columna-solo-pc";
    private static final String MARCA_RAYADA = "creconf-grid-rayada";

    /**
     * El navegador avisa al servidor solo cuando la pantalla cruza un punto de
     * corte (al girar el celular o cambiar el tamaño de la ventana), no en cada pixel.
     */
    private static final String VIGILAR_TAMANO = """
            const el = this;
            const tablet = window.matchMedia('(min-width: %dpx)');
            const pc = window.matchMedia('(min-width: %dpx)');
            const avisar = () => el.dispatchEvent(new CustomEvent('%s',
                { detail: pc.matches ? 'PC' : tablet.matches ? 'TABLET' : 'CELULAR' }));
            tablet.addEventListener('change', avisar);
            pc.addEventListener('change', avisar);
            avisar();
            """.formatted(TABLET_DESDE, PC_DESDE, EVENTO);

    /** Tamaño actual y quienes quieren enterarse de un cambio, uno por pestaña del navegador (UI). */
    private static final class Estado implements Serializable {
        private Tamano tamano;
        private final List<SerializableConsumer<Tamano>> oyentes = new ArrayList<>();
    }

    private Responsivo() {
    }

    /** Tamaño de la pantalla de quien esta usando la app ahora (PC si no se sabe). */
    public static Tamano actual() {
        UI ui = UI.getCurrent();
        return ui == null ? Tamano.PC : estado(ui).tamano;
    }

    public static boolean esCelular() {
        return actual() == Tamano.CELULAR;
    }

    /**
     * Ejecuta {@code accion} con el tamaño actual cada vez que el componente se
     * muestra, y de nuevo cada vez que la pantalla cruza un punto de corte.
     */
    public static void alCambiar(Component componente, SerializableConsumer<Tamano> accion) {
        componente.addAttachListener(e -> escuchar(e.getUI(), accion));
        componente.addDetachListener(e -> estado(e.getUI()).oyentes.remove(accion));
        componente.getUI().ifPresent(ui -> escuchar(ui, accion));
    }

    private static void escuchar(UI ui, SerializableConsumer<Tamano> accion) {
        Estado estado = estado(ui);
        if (!estado.oyentes.contains(accion)) {
            estado.oyentes.add(accion);
        }
        accion.accept(estado.tamano);
    }

    private static Estado estado(UI ui) {
        Estado estado = ComponentUtil.getData(ui, Estado.class);
        if (estado == null) {
            estado = new Estado();
            // Primera idea por el navegador (para no dibujar la tabla y enseguida las tarjetas);
            // el ancho real llega en cuanto el navegador responde.
            estado.tamano = segunNavegador();
            ComponentUtil.setData(ui, Estado.class, estado);
            Estado nuevo = estado;
            ui.getElement().addEventListener(EVENTO, e -> cambiar(nuevo, e.getEventData().getString("event.detail")))
                    .addEventData("event.detail");
            ui.getElement().executeJs(VIGILAR_TAMANO);
        }
        return estado;
    }

    private static void cambiar(Estado estado, String nombre) {
        Tamano nuevo;
        try {
            nuevo = Tamano.valueOf(nombre);
        } catch (IllegalArgumentException | NullPointerException e) {
            return;
        }
        if (nuevo == estado.tamano) {
            return;
        }
        estado.tamano = nuevo;
        List.copyOf(estado.oyentes).forEach(o -> o.accept(nuevo));
    }

    private static Tamano segunNavegador() {
        VaadinSession sesion = VaadinSession.getCurrent();
        WebBrowser navegador = sesion == null ? null : sesion.getBrowser();
        String agente = navegador == null ? null : navegador.getBrowserApplication();
        if (agente == null) {
            return Tamano.PC;
        }
        if (agente.contains("Mobi")) {          // celulares Android y iPhone
            return Tamano.CELULAR;
        }
        if (navegador.isAndroid() || agente.contains("iPad") || agente.contains("Tablet")) {
            return Tamano.TABLET;
        }
        return Tamano.PC;
    }

    // ------------------------------------------------------------------ listas (Grid)

    /**
     * En el celular la lista se ve como tarjetas, una por fila: se agrega una
     * columna con la tarjeta y se ocultan las demas. En tablet y PC se ve la
     * tabla (en tablet sin las columnas marcadas con {@link #soloPc}). Es la
     * misma Grid: la carga por paginas, el clic en la fila y los detalles siguen igual.
     */
    public static <T> Grid<T> tarjetas(Grid<T> grid, SerializableFunction<T, Component> tarjeta) {
        Grid.Column<T> columna = grid.addComponentColumn(tarjeta::apply).setFlexGrow(1);
        columna.setResizable(false);
        columna.setVisible(false);
        ComponentUtil.setData(columna, MARCA_TARJETA, Boolean.TRUE);
        alCambiar(grid, tamano -> mostrar(grid, tamano));
        return grid;
    }

    /** Columnas secundarias: en la tablet no entran y se ocultan (en el celular van en la tarjeta). */
    public static void soloPc(Grid.Column<?>... columnas) {
        for (Grid.Column<?> c : columnas) {
            ComponentUtil.setData(c, MARCA_SOLO_PC, Boolean.TRUE);
        }
    }

    private static <T> void mostrar(Grid<T> grid, Tamano tamano) {
        for (Grid.Column<T> c : grid.getColumns()) {
            boolean esTarjeta = ComponentUtil.getData(c, MARCA_TARJETA) != null;
            boolean soloPc = ComponentUtil.getData(c, MARCA_SOLO_PC) != null;
            c.setVisible(switch (tamano) {
                case CELULAR -> esTarjeta;
                case TABLET -> !esTarjeta && !soloPc;
                case PC -> !esTarjeta;
            });
        }
        // Las tarjetas no llevan rayas de fila (se recuerdan para volver a la tabla)
        if (ComponentUtil.getData(grid, MARCA_RAYADA) == null) {
            ComponentUtil.setData(grid, MARCA_RAYADA,
                    grid.getThemeNames().contains(GridVariant.LUMO_ROW_STRIPES.getVariantName()));
        }
        boolean rayada = Boolean.TRUE.equals(ComponentUtil.getData(grid, MARCA_RAYADA));
        if (tamano == Tamano.CELULAR) {
            grid.addThemeName("tarjetas");
            grid.removeThemeVariants(GridVariant.LUMO_ROW_STRIPES);
        } else {
            grid.removeThemeName("tarjetas");
            if (rayada) {
                grid.addThemeVariants(GridVariant.LUMO_ROW_STRIPES);
            }
        }
    }
}
