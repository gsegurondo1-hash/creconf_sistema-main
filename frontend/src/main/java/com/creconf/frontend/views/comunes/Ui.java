package com.creconf.frontend.views.comunes;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.ComponentEventListener;
import com.vaadin.flow.component.ClickEvent;
import com.vaadin.flow.component.HasStyle;
import com.vaadin.flow.component.contextmenu.MenuItem;
import com.vaadin.flow.component.menubar.MenuBar;
import com.vaadin.flow.component.menubar.MenuBarVariant;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.value.ValueChangeMode;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.NotificationVariant;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.data.binder.ValidationException;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Piezas comunes de todas las pantallas, para que se vean y se comporten
 * igual: encabezado con acciones, barra de filtros, etiquetas de estado,
 * dialogos de formulario y de confirmacion, avisos.
 */
public final class Ui {

    /** Color de una etiqueta de estado (ver styles.css, clase "etiqueta"). */
    public enum Tono {
        NEUTRO("neutro"), INFO("info"), EXITO("exito"), ALERTA("alerta"), ERROR("error"), APAGADO("apagado");

        final String clase;

        Tono(String clase) {
            this.clase = clase;
        }
    }

    /** Accion de "Guardar" de un dialogo: si Binder encuentra errores, el dialogo sigue abierto. */
    @FunctionalInterface
    public interface Guardar {
        void guardar() throws ValidationException;
    }

    private Ui() {
    }

    // ------------------------------------------------------------------ estructura

    /** Titulo de la pantalla a la izquierda y sus acciones principales a la derecha. */
    public static HorizontalLayout encabezado(String titulo, Component... acciones) {
        H2 h2 = new H2(titulo);
        h2.addClassName("titulo-pantalla");
        HorizontalLayout fila = new HorizontalLayout(h2);
        fila.add(acciones);
        fila.setWidthFull();
        fila.setAlignItems(FlexComponent.Alignment.CENTER);
        fila.expand(h2);
        fila.addClassName("encabezado-pantalla");
        return fila;
    }

    /**
     * Fila de filtros encima de una lista; se acomoda en varias lineas si no entra.
     * En el celular los filtros se pliegan detras de un boton "Filtros", salvo
     * la busqueda ({@link #busqueda}), que queda siempre a la vista.
     */
    public static Component filtros(Component... campos) {
        HorizontalLayout fila = new HorizontalLayout(campos);
        fila.setWidthFull();
        fila.setAlignItems(FlexComponent.Alignment.BASELINE);
        fila.addClassName("barra-filtros");
        boolean hayPlegables = Arrays.stream(campos)
                .anyMatch(c -> !(c instanceof HasStyle s && s.hasClassName(SIEMPRE_VISIBLE)));
        if (!hayPlegables) {
            return fila;
        }
        Div contenedor = new Div(fila);
        contenedor.addClassName("filtros");
        Button mostrar = secundario("Filtros", VaadinIcon.FILTER, null);
        mostrar.addClassNames("boton-filtros", "solo-celular");
        mostrar.addClickListener(e -> {
            boolean abrir = !contenedor.hasClassName("abierto");
            contenedor.setClassName("abierto", abrir);
            mostrar.setText(abrir ? "Ocultar filtros" : "Filtros");
        });
        contenedor.add(mostrar);
        return contenedor;
    }

    private static final String SIEMPRE_VISIBLE = "siempre-visible";

    /** Campo de busqueda de una lista (lupa, boton para borrar); en el celular no se pliega. */
    public static TextField busqueda(String placeholder, Runnable alCambiar) {
        TextField t = new TextField();
        t.setPlaceholder(placeholder);
        t.setAriaLabel(placeholder);
        t.setPrefixComponent(VaadinIcon.SEARCH.create());
        t.setClearButtonVisible(true);
        t.setValueChangeMode(ValueChangeMode.LAZY);
        t.addValueChangeListener(e -> alCambiar.run());
        t.addClassNames("campo-busqueda", SIEMPRE_VISIBLE);
        return t;
    }

    /**
     * Varios campos en una fila (p. ej. "agregar linea": producto, cantidad, precio, boton).
     * Salta de linea si no entra y en el celular los pone uno debajo de otro, a todo el ancho.
     */
    public static HorizontalLayout filaCampos(Component... campos) {
        HorizontalLayout fila = new HorizontalLayout(campos);
        fila.setAlignItems(FlexComponent.Alignment.BASELINE);
        fila.addClassName("fila-campos");
        return fila;
    }

    /**
     * Columnas de un formulario segun el ancho que tiene: 1 en el celular, 2 desde
     * 30em (tablet o dialogo) y {@code enPc} desde 50em. Asi todos se acomodan igual.
     */
    public static FormLayout columnas(FormLayout form, int enPc) {
        List<FormLayout.ResponsiveStep> pasos = new ArrayList<>();
        pasos.add(new FormLayout.ResponsiveStep("0", 1));
        if (enPc >= 2) {
            pasos.add(new FormLayout.ResponsiveStep("30em", 2));
        }
        if (enPc > 2) {
            pasos.add(new FormLayout.ResponsiveStep("50em", enPc));
        }
        form.setResponsiveSteps(pasos);
        return form;
    }

    /** Estilo comun de las listas. */
    public static <T> Grid<T> lista(Grid<T> grid) {
        grid.addThemeVariants(GridVariant.LUMO_ROW_STRIPES, GridVariant.LUMO_WRAP_CELL_CONTENT);
        grid.getColumns().forEach(c -> c.setResizable(true));
        grid.setEmptyStateText("No hay registros para mostrar.");
        return grid;
    }

    /** Texto gris para "no hay datos" o ayudas dentro de una pantalla. */
    public static Paragraph ayuda(String texto) {
        Paragraph p = new Paragraph(texto);
        p.addClassName("texto-ayuda");
        return p;
    }

    /** Par etiqueta/valor de solo lectura (fichas de resumen). */
    public static Div dato(String etiqueta, Component valor) {
        Span e = new Span(etiqueta);
        e.addClassName("dato-etiqueta");
        Div d = new Div(e, valor);
        d.addClassName("dato");
        return d;
    }

    public static Div dato(String etiqueta, String valor) {
        return dato(etiqueta, new Span(valor == null || valor.isBlank() ? "—" : valor));
    }

    /** Grilla de datos de solo lectura, en columnas. */
    public static Div ficha(Component... datos) {
        Div d = new Div(datos);
        d.addClassName("ficha");
        return d;
    }

    // ------------------------------------------------------------------ botones y etiquetas

    /** accion puede ser null si el click se agrega despues. */
    public static Button primario(String texto, VaadinIcon icono, ComponentEventListener<ClickEvent<Button>> accion) {
        Button b = secundario(texto, icono, accion);
        b.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        return b;
    }

    public static Button secundario(String texto, VaadinIcon icono, ComponentEventListener<ClickEvent<Button>> accion) {
        Button b = new Button(texto);
        if (icono != null) {
            b.setIcon(icono.create());
        }
        if (accion != null) {
            b.addClickListener(accion);
        }
        return b;
    }

    /** Boton de icono para la columna "Acciones", con descripcion al pasar el mouse. */
    public static Button icono(VaadinIcon icono, String descripcion, ComponentEventListener<ClickEvent<Button>> accion) {
        Button b = new Button(icono.create(), accion);
        b.addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE, ButtonVariant.LUMO_ICON);
        b.setTooltipText(descripcion);
        b.setAriaLabel(descripcion);
        return b;
    }

    /** Columna "Acciones" de la tabla: un boton de icono por accion (con su descripcion al pasar el mouse). */
    public static HorizontalLayout acciones(List<Accion> acciones) {
        HorizontalLayout h = new HorizontalLayout();
        for (Accion a : acciones) {
            Button b = icono(a.icono(), a.texto(), e -> a.alElegir().run());
            colorear(b, a);
            h.add(b);
        }
        h.setSpacing(false);
        h.addClassName("acciones-fila");
        return h;
    }

    /**
     * Columna "Acciones" de una tabla: fija a la derecha (si la tabla no entra a lo
     * ancho, las demas columnas se desplazan por debajo y las acciones siguen a la vista)
     * y con ancho para su maximo de botones (setAutoWidth mide solo las primeras filas y
     * en las demas los iconos se cortaban). El ancho sale de las variables de Lumo, asi
     * crece solo en pantallas tactiles.
     */
    public static <T> Grid.Column<T> anchoAcciones(Grid.Column<T> columna, int maximoDeAcciones) {
        columna.setFrozenToEnd(true);
        columna.setAutoWidth(false);
        columna.setFlexGrow(0);
        columna.setWidth("calc(" + maximoDeAcciones + " * var(--lumo-size-m) + var(--lumo-space-l))");
        return columna;
    }

    /** Menu "⋯" con las acciones (tarjetas del celular): cada una con icono y texto, comodo para el dedo. */
    public static Component menuAcciones(List<Accion> acciones) {
        MenuBar menu = new MenuBar();
        menu.addThemeVariants(MenuBarVariant.LUMO_TERTIARY_INLINE, MenuBarVariant.LUMO_ICON);
        menu.addClassName("menu-acciones");
        MenuItem raiz = menu.addItem(VaadinIcon.ELLIPSIS_DOTS_V.create());
        raiz.getElement().setAttribute("aria-label", "Acciones");
        for (Accion a : acciones) {
            Div opcion = new Div(a.icono().create(), new Span(a.texto()));
            opcion.addClassName("opcion-con-icono");
            if (a.tono() != null) {
                opcion.addClassName("texto-" + a.tono().clase);
            }
            MenuItem item = raiz.getSubMenu().addItem(opcion, e -> a.alElegir().run());
            item.setEnabled(a.habilitada());
        }
        return menu;
    }

    /** Acciones como botones con texto (pie de las tarjetas: completar, verificar, rechazar...). */
    public static Component botones(List<Accion> acciones, ButtonVariant... variantes) {
        Div fila = new Div();
        fila.addClassName("tl-pie");
        for (Accion a : acciones) {
            Button b = secundario(a.texto(), a.icono(), e -> a.alElegir().run());
            b.addThemeVariants(variantes);
            colorear(b, a);
            fila.add(b);
        }
        return fila;
    }

    private static void colorear(Button b, Accion a) {
        if (a.tono() == Tono.EXITO) {
            b.addThemeVariants(ButtonVariant.LUMO_SUCCESS);
        } else if (a.tono() == Tono.ERROR) {
            b.addThemeVariants(ButtonVariant.LUMO_ERROR);
        }
        b.setEnabled(a.habilitada());
    }

    public static Span etiqueta(String texto, Tono tono) {
        Span s = new Span(texto);
        s.addClassNames("etiqueta", tono.clase);
        return s;
    }

    /** Recuadro de color para mensajes largos dentro de pantallas y dialogos (a diferencia de etiqueta, hace salto de linea). */
    public static Div caja(String texto, Tono tono) {
        Div d = new Div(new Span(texto));
        d.addClassNames("caja", tono.clase);
        return d;
    }

    /** Punto de color + texto (semaforo de stock). */
    public static Span semaforo(String texto, Tono tono) {
        Span s = new Span(texto);
        s.addClassNames("semaforo", tono.clase);
        return s;
    }

    // ------------------------------------------------------------------ avisos y dialogos

    public static void exito(String mensaje) {
        Notification n = Notification.show(mensaje, 3500, Notification.Position.BOTTOM_END);
        n.addThemeVariants(NotificationVariant.LUMO_SUCCESS);
    }

    public static void aviso(String mensaje) {
        Notification n = Notification.show(mensaje, 6000, Notification.Position.TOP_CENTER);
        n.addThemeVariants(NotificationVariant.LUMO_CONTRAST);
    }

    /**
     * Dialogo de formulario (crear/editar). Guardar ejecuta la accion y cierra;
     * si hay errores de validacion o el servicio rechaza (el manejador global
     * muestra el motivo), el dialogo queda abierto para corregir.
     */
    public static Dialog dialogo(String titulo, Component contenido, String textoGuardar, Guardar guardar) {
        Dialog d = new Dialog();
        d.setHeaderTitle(titulo);
        d.add(contenido);
        d.addClassName("dialogo-formulario");
        d.setCloseOnOutsideClick(false);

        Button cancelar = new Button("Cancelar", e -> d.close());
        Button ok = primario(textoGuardar, null, null);
        ok.addClickListener(e -> {
            try {
                guardar.guardar();
                d.close();
            } catch (ValidationException invalido) {
                // Binder ya marco en rojo los campos con error
            }
        });
        // Enter guarda, salvo que haya un texto de varias lineas (ahi Enter es salto de linea) o un combo que
        // acepta lo que se escribe (ahi Enter confirma el nombre nuevo; si guardara, se perderia lo escrito)
        if (!tieneAreaDeTexto(contenido)) {
            ok.addClickShortcut(com.vaadin.flow.component.Key.ENTER);
        }
        d.getFooter().add(cancelar, ok);
        d.open();
        return d;
    }

    private static boolean tieneAreaDeTexto(Component c) {
        return c instanceof com.vaadin.flow.component.textfield.TextArea
                || (c instanceof com.vaadin.flow.component.combobox.ComboBox<?> combo && combo.isAllowCustomValue())
                || c.getChildren().anyMatch(Ui::tieneAreaDeTexto);
    }

    /** Dialogo solo para mirar (ficha, listas): un boton "Cerrar". Pantalla completa en el celular. */
    public static Dialog ver(String titulo, Component contenido) {
        Dialog d = new Dialog();
        d.setHeaderTitle(titulo);
        d.add(contenido);
        d.addClassName("dialogo-formulario");
        d.getFooter().add(new Button("Cerrar", e -> d.close()));
        d.open();
        return d;
    }

    /** Para validaciones propias dentro de un Guardar: {@code throw Ui.incompleto();} deja el dialogo abierto. */
    public static ValidationException incompleto() {
        return new ValidationException(List.of(), List.of());
    }

    /** Confirmacion antes de una accion que no se puede deshacer. */
    public static Dialog confirmar(String titulo, String mensaje, String textoAccion, Runnable accion) {
        Dialog d = new Dialog();
        d.setHeaderTitle(titulo);
        d.add(new Paragraph(mensaje));
        d.addClassName("dialogo-confirmar");
        Button cancelar = new Button("Volver", e -> d.close());
        Button ok = new Button(textoAccion, e -> {
            d.close();
            accion.run();
        });
        ok.addThemeVariants(ButtonVariant.LUMO_PRIMARY, ButtonVariant.LUMO_ERROR);
        d.getFooter().add(cancelar, ok);
        d.open();
        return d;
    }

    // ------------------------------------------------------------------ campos

    /** Selector de fecha en español, formato dd/MM/aaaa, semana desde el lunes. */
    public static DatePicker fecha(String etiqueta) {
        DatePicker p = new DatePicker(etiqueta);
        DatePicker.DatePickerI18n i18n = new DatePicker.DatePickerI18n();
        i18n.setMonthNames(List.of("enero", "febrero", "marzo", "abril", "mayo", "junio", "julio",
                "agosto", "septiembre", "octubre", "noviembre", "diciembre"));
        i18n.setWeekdays(List.of("domingo", "lunes", "martes", "miércoles", "jueves", "viernes", "sábado"));
        i18n.setWeekdaysShort(List.of("dom", "lun", "mar", "mié", "jue", "vie", "sáb"));
        i18n.setFirstDayOfWeek(1);
        i18n.setToday("Hoy");
        i18n.setCancel("Cancelar");
        i18n.setDateFormat("dd/MM/yyyy");
        p.setI18n(i18n);
        return p;
    }
}
