package com.creconf.frontend.views;

import com.creconf.backend.entity.TemaVisual;
import com.creconf.backend.seguridad.CuentaCreconf;
import com.creconf.backend.seguridad.PoliticaContrasena;
import com.creconf.backend.service.NotificacionService;
import com.creconf.backend.service.UsuarioService;
import com.creconf.frontend.seguridad.UsuarioActual;
import com.creconf.frontend.views.comunes.*;
import com.creconf.frontend.views.cuenta.MiCuentaView;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.HasElement;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.PasswordField;
import com.vaadin.flow.component.applayout.AppLayout;
import com.vaadin.flow.component.applayout.DrawerToggle;
import com.vaadin.flow.component.avatar.Avatar;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.contextmenu.MenuItem;
import com.vaadin.flow.component.contextmenu.SubMenu;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.component.html.Nav;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.menubar.MenuBar;
import com.vaadin.flow.component.menubar.MenuBarVariant;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.Scroller;
import com.vaadin.flow.component.sidenav.SideNav;
import com.vaadin.flow.component.sidenav.SideNavItem;
import com.vaadin.flow.router.AfterNavigationEvent;
import com.vaadin.flow.router.AfterNavigationObserver;
import com.vaadin.flow.router.HighlightConditions;
import com.vaadin.flow.router.RouterLink;
import com.vaadin.flow.server.auth.AccessAnnotationChecker;
import com.vaadin.flow.theme.lumo.LumoUtility;

import java.util.List;

/**
 * Marco de la aplicacion: barra superior (usuario conectado y "Cerrar
 * sesion"), menu lateral agrupado por secciones y, en el celular, una barra
 * inferior con las pantallas mas usadas del rol. Cada usuario ve solo las
 * secciones que tienen al menos una pantalla que su rol puede abrir.
 *
 * Por debajo de 1024 px (celular y tablet) el menu lateral se oculta y se abre
 * con la hamburguesa, y la barra superior se compacta (ver styles.css).
 */
public class MainLayout extends AppLayout implements AfterNavigationObserver {


    /** Donde se dibuja la pantalla actual (con su propio scroll); debajo va la barra inferior. */
    private final Div zonaVista = new Div();
    /** Avisos del usuario (V21); se recuentan en cada navegacion. */
    private Campana campana;

    public MainLayout(UsuarioActual usuarioActual, AccessAnnotationChecker permisos, UsuarioService usuarios,
                      NotificacionService avisos, com.creconf.backend.service.RecordatorioService recordatorios) {
        CuentaCreconf cuenta = usuarioActual.cuentaOpcional().orElse(null);
        if (cuenta == null) {           // sesion de una version anterior de la app: se vuelve a entrar
            usuarioActual.cerrarSesion();
            return;
        }

        // Tema guardado del usuario (V16): se pinta al entrar, en cualquier equipo.
        TemaVisual tema = usuarios.temaPreferido(cuenta.getIdUsuario());
        UI ui = UI.getCurrent();
        if (ui != null) {
            Tema.aplicar(ui, tema);
        }

        DrawerToggle hamburguesa = new DrawerToggle();
        hamburguesa.setAriaLabel("Abrir el menú");
        hamburguesa.addClassName("no-pc");   // en la PC el menu siempre esta a la vista (Figma)
        campana = new Campana(avisos, recordatorios, permisos, usuarioActual);
        addToNavbar(hamburguesa, barraSuperior(cuenta, usuarioActual, usuarios, tema, campana));
        Scroller desplazable = new Scroller(menu(permisos));
        desplazable.addClassName("menu-desplazable");
        addToDrawer(marca(), desplazable, pieDelMenu(cuenta, usuarioActual));
        setPrimarySection(Section.DRAWER);
        // En modo superpuesto (celular/tablet) el menu se cierra al elegir una opcion. Flow avisa
        // cada navegacion con "vaadin-navigated" (el valor por defecto es el del router antiguo).
        getElement().setProperty("closeDrawerOn", "vaadin-navigated");

        zonaVista.addClassName("zona-vista");
        Div marco = new Div(zonaVista, barraInferior(usuarioActual, permisos));
        marco.addClassName("marco-contenido");
        setContent(marco);
        Teclados.instalar(this);
    }

    // ------------------------------------------------------------------ contenido

    /** La pantalla va dentro de zonaVista, no como contenido directo, para dejar lugar a la barra inferior. */
    @Override
    public void showRouterLayoutContent(HasElement content) {
        zonaVista.getElement().removeAllChildren();
        if (content != null) {
            zonaVista.getElement().appendChild(content.getElement());
        }
    }

    @Override
    public void removeRouterLayoutContent(HasElement oldContent) {
        if (oldContent != null) {
            zonaVista.getElement().removeChild(oldContent.getElement());
        }
    }

    // ------------------------------------------------------------------ barra superior

    /** "Cambiar contraseña" de la barra superior: pide la actual y la nueva dos veces. */
    private static void cambiarContrasena(Integer idUsuario, UsuarioService usuarios) {
        PasswordField actual = new PasswordField("Contraseña actual");
        actual.setWidthFull();
        PasswordField nueva = new PasswordField("Contraseña nueva");
        nueva.setWidthFull();
        nueva.setHelperText("Mínimo 8 caracteres, con al menos una letra y un número.");
        PasswordField repetir = new PasswordField("Repite la contraseña nueva");
        repetir.setWidthFull();
        VerticalLayout campos = new VerticalLayout(actual, nueva, repetir);
        campos.setPadding(false);

        Ui.dialogo("Cambiar contraseña", campos, "Guardar contraseña", () -> {
            actual.setInvalid(actual.isEmpty());
            actual.setErrorMessage("Escribe tu contraseña actual");
            nueva.setInvalid(!PoliticaContrasena.cumple(nueva.getValue()));
            nueva.setErrorMessage(PoliticaContrasena.MENSAJE);
            repetir.setInvalid(!nueva.getValue().equals(repetir.getValue()));
            repetir.setErrorMessage("Las dos contraseñas no coinciden");
            if (actual.isInvalid() || nueva.isInvalid() || repetir.isInvalid()) {
                throw Ui.incompleto();
            }
            usuarios.cambiarPassword(idUsuario, actual.getValue(), nueva.getValue());
            Ui.exito("Contraseña cambiada. Úsala la próxima vez que inicies sesión.");
        }).addClassName("dialogo-angosto");
    }

    /**
     * Barra superior (diseño 2026): en el celular y la tablet, la marca (el menu lateral esta oculto);
     * a la derecha el boton sol/luna y el avatar con las opciones de la cuenta.
     */
    private static HorizontalLayout barraSuperior(CuentaCreconf cuenta, UsuarioActual usuarioActual,
                                                  UsuarioService usuarios, TemaVisual tema, Campana campana) {
        Component marcaCompacta = marca();
        marcaCompacta.addClassName("no-pc");
        Div espacio = new Div();
        Tema.Boton botonTema = new Tema.Boton(tema, nuevo -> usuarios.cambiarTema(cuenta.getIdUsuario(), nuevo));

        HorizontalLayout barra = new HorizontalLayout(marcaCompacta, espacio, campana, botonTema,
                menuDeUsuario(cuenta, usuarioActual, usuarios));
        barra.setAlignItems(FlexComponent.Alignment.CENTER);
        barra.expand(espacio);
        barra.setWidthFull();
        barra.addClassNames(LumoUtility.Padding.End.MEDIUM, "barra-superior");
        return barra;
    }

    /** Isotipo (el cuadrado morado con la doble C) y el nombre. Arriba del menu lateral. */
    private static Div marca() {
        Image isotipo = new Image("images/isotipo.png", "");
        isotipo.addClassName("isotipo");
        Span nombre = new Span("CRECONF");
        nombre.addClassName("nombre-marca");
        Div marca = new Div(isotipo, nombre);
        marca.addClassName("marca-menu");
        return marca;
    }

    /** Pie del menu lateral: quien esta conectado y "Cerrar sesión". */
    private static Div pieDelMenu(CuentaCreconf cuenta, UsuarioActual usuarioActual) {
        Div quien = quienSoy(cuenta);
        quien.addClassName("quien-soy");
        Button salir = Ui.icono(VaadinIcon.SIGN_OUT, "Cerrar sesión", e -> usuarioActual.cerrarSesion());
        Div pie = new Div(quien, salir);
        pie.addClassName("pie-menu");
        return pie;
    }

    /** Avatar de la barra superior: al tocarlo, nombre, rol y las opciones de la cuenta. */
    private static Component menuDeUsuario(CuentaCreconf cuenta, UsuarioActual usuarioActual, UsuarioService usuarios) {
        Avatar avatar = new Avatar(cuenta.getNombre());
        MenuBar menu = new MenuBar();
        menu.addThemeVariants(MenuBarVariant.LUMO_TERTIARY_INLINE);
        menu.addClassNames("menu-usuario");
        MenuItem raiz = menu.addItem(avatar);
        raiz.getElement().setAttribute("aria-label", "Mi cuenta: " + cuenta.getNombre());

        SubMenu opciones = raiz.getSubMenu();
        opciones.addItem(quienSoy(cuenta), e -> e.getSource().getUI().ifPresent(ui -> ui.navigate(MiCuentaView.class)));
        opciones.addSeparator();
        opciones.addItem(conIcono(VaadinIcon.USER, "Mi cuenta"),
                e -> e.getSource().getUI().ifPresent(ui -> ui.navigate(MiCuentaView.class)));
        opciones.addItem(conIcono(VaadinIcon.KEY, "Cambiar contraseña"),
                e -> cambiarContrasena(cuenta.getIdUsuario(), usuarios));
        opciones.addItem(conIcono(VaadinIcon.SIGN_OUT, "Cerrar sesión"), e -> usuarioActual.cerrarSesion());
        return menu;
    }

    private static Div quienSoy(CuentaCreconf cuenta) {
        Span nombre = new Span(cuenta.getNombre());
        nombre.addClassNames(LumoUtility.FontWeight.SEMIBOLD);
        Span rol = new Span(cuenta.getNombreRol());
        rol.addClassNames(LumoUtility.TextColor.SECONDARY, LumoUtility.FontSize.XSMALL);
        Div quien = new Div(nombre, rol);
        quien.addClassNames(LumoUtility.Display.FLEX, LumoUtility.FlexDirection.COLUMN, LumoUtility.LineHeight.XSMALL);
        return quien;
    }

    private static Div conIcono(VaadinIcon icono, String texto) {
        Div d = new Div(icono.create(), new Span(texto));
        d.addClassName("opcion-con-icono");
        return d;
    }

    // ------------------------------------------------------------------ barra inferior (celular)

    /** 3-4 accesos del rol, siempre visibles abajo en el celular (en tablet y PC no se muestra). */
    private static Component barraInferior(UsuarioActual usuario, AccessAnnotationChecker permisos) {
        Nav barra = new Nav();
        barra.addClassNames("barra-inferior", "solo-celular");
        barra.getElement().setAttribute("aria-label", "Accesos rápidos");
        for (Menu.Atajo atajo : Menu.barraInferior(usuario)) {
            if (!permisos.hasAccess(atajo.vista())) {
                continue;
            }
            Span texto = new Span(atajo.titulo());
            RouterLink enlace = new RouterLink();
            enlace.setRoute(atajo.vista());
            enlace.add(atajo.icono().create(), texto);
            enlace.addClassName("atajo");
            // Inicio ("") solo se resalta en el inicio; los demas tambien en sus sub-pantallas (pedidos/12)
            enlace.setHighlightCondition(atajo.vista() == InicioView.class
                    ? HighlightConditions.sameLocation() : HighlightConditions.locationPrefix());
            barra.add(enlace);
        }
        return barra;
    }

    // ------------------------------------------------------------------ menu lateral

    @Override
    public void afterNavigation(AfterNavigationEvent event) {
        if (campana != null) {
            campana.refrescar();
        }
        // respaldo por si el navegador no avisó la navegacion: en modo superpuesto el menu se cierra
        if (isOverlay()) {
            setDrawerOpened(false);
        }
    }

    /**
     * Menu lateral del diseño 2026 (Figma, "Inicio del Administrador"): Inicio arriba y luego una
     * lista plana por seccion, con el titulo de la seccion en mayusculas pequeñas y sin plegar.
     * Cada seccion aparece solo si el rol puede abrir al menos una de sus pantallas.
     */
    private static Div menu(AccessAnnotationChecker permisos) {
        SideNav inicio = new SideNav();
        inicio.addItem(new SideNavItem("Inicio", InicioView.class, VaadinIcon.HOME.create()));
        Div menu = new Div(inicio);
        menu.addClassName("menu-secciones");

        for (Menu.Seccion seccion : Menu.Seccion.values()) {
            List<Menu.Opcion> visibles = Menu.OPCIONES.stream()
                    .filter(o -> o.seccion() == seccion && permisos.hasAccess(o.vista()))
                    .toList();
            if (visibles.isEmpty()) {
                continue;
            }
            SideNav nav = new SideNav(seccion.titulo);
            nav.setCollapsible(false);
            visibles.forEach(o -> nav.addItem(new SideNavItem(o.titulo(), o.vista(), o.icono().create())));
            menu.add(nav);
        }
        return menu;
    }
}
