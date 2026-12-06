package com.creconf.frontend.views.administracion;

import com.creconf.backend.dto.GestionUsuarios.Eliminacion;
import com.creconf.backend.dto.GestionUsuarios.EstadoCuenta;
import com.creconf.backend.dto.GestionUsuarios.Fila;
import com.creconf.backend.dto.GestionUsuarios.NuevoUsuario;
import com.creconf.backend.dto.GestionUsuarios.RolAsignable;
import com.creconf.backend.seguridad.Roles;
import com.creconf.backend.service.GestionUsuariosService;
import com.creconf.frontend.seguridad.UsuarioActual;
import com.creconf.frontend.views.Formatos;
import com.creconf.frontend.views.MainLayout;
import com.creconf.frontend.views.comunes.*;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridVariant;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.EmailField;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.value.ValueChangeMode;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import jakarta.annotation.security.RolesAllowed;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Administracion de usuarios: alta por invitacion (el administrador no
 * escribe contraseñas), cambio de rol, desbloqueo, reenvio del enlace,
 * habilitar/deshabilitar y eliminar. Solo el Administrador.
 */
@Route(value = "usuarios", layout = MainLayout.class)
@PageTitle("Usuarios | CRECONF")
@RolesAllowed({Roles.ADMINISTRADOR})
public class UsuariosView extends VerticalLayout {

    private final GestionUsuariosService usuarios;
    private final UsuarioActual usuarioActual;
    private final com.creconf.backend.service.MfaService mfa;
    private final Grid<Fila> grid = new Grid<>();
    private final TextField busqueda = Ui.busqueda("Buscar por correo o nombre", this::refrescar);

    public UsuariosView(GestionUsuariosService usuarios, UsuarioActual usuarioActual,
                        com.creconf.backend.service.MfaService mfa) {
        this.mfa = mfa;
        this.usuarios = usuarios;
        this.usuarioActual = usuarioActual;
        setSizeFull();

        grid.addColumn(Fila::correo).setHeader("Correo").setAutoWidth(true).setFlexGrow(1);
        var nombre = grid.addColumn(Fila::nombre).setHeader("Nombre").setAutoWidth(true).setFlexGrow(1);
        grid.addColumn(Fila::rol).setHeader("Rol").setAutoWidth(true).setFlexGrow(0);
        var area = grid.addColumn(f -> f.area() == null ? "—" : f.area()).setHeader("Área").setAutoWidth(true).setFlexGrow(0);
        // ancho fijo: "Bloqueado hasta HH:mm" es mas largo que lo que mide setAutoWidth en las primeras filas
        grid.addComponentColumn(UsuariosView::estado).setHeader("Estado").setWidth("12.5rem").setFlexGrow(0);
        var ultimoAcceso = grid.addColumn(UsuariosView::ultimoAcceso).setHeader("Último acceso").setAutoWidth(true).setFlexGrow(0);
        Ui.anchoAcciones(grid.addComponentColumn(f -> Ui.acciones(acciones(f))).setHeader("Acciones"), 5);
        Ui.lista(grid).setSizeFull();
        // en la tablet no entra todo: el correo ya identifica al usuario (el nombre sigue en PC y en la tarjeta)
        Responsivo.soloPc(nombre, area, ultimoAcceso);
        Responsivo.tarjetas(grid, f -> new Tarjeta(f.nombre())
                .subtitulo(f.correo())
                .etiquetas(estado(f))
                .dato("Rol", f.rol())
                .dato("Área", f.area())
                .dato("Último acceso", ultimoAcceso(f))
                .acciones(acciones(f)));
        // Compacta: con 7 columnas y hasta 5 acciones debe entrar completa a 1366 px
        grid.addThemeVariants(GridVariant.LUMO_COMPACT);
        grid.setEmptyStateText("No hay usuarios con esa búsqueda.");

        add(Ui.encabezado("Usuarios", Ui.primario("Agregar usuario", VaadinIcon.PLUS, e -> agregar())),
                Ui.filtros(busqueda),
                Ui.ayuda("Cada correo es único y su rol decide qué pantallas ve. Al agregar un usuario, el sistema le "
                        + "envía un correo para que cree su contraseña: aquí nunca se escriben contraseñas."),
                grid);
        refrescar();
    }

    private void refrescar() {
        grid.setItems(usuarios.listar(busqueda.getValue()));
    }

    private static String ultimoAcceso(Fila f) {
        return f.ultimoAcceso() == null ? "Nunca" : Formatos.fechaHora(f.ultimoAcceso());
    }

    private static Span estado(Fila f) {
        return switch (f.estado()) {
            case ACTIVO -> Ui.etiqueta(EstadoCuenta.ACTIVO.getEtiqueta(), Ui.Tono.EXITO);
            case DESHABILITADO -> Ui.etiqueta(EstadoCuenta.DESHABILITADO.getEtiqueta(), Ui.Tono.APAGADO);
            case BLOQUEADO -> {
                // El bloqueo dura minutos: basta la hora. La fecha completa queda al pasar el mouse.
                Span etiqueta = Ui.etiqueta("Bloqueado hasta " + Formatos.hora(f.bloqueadoHasta()), Ui.Tono.ALERTA);
                etiqueta.setTitle("Bloqueado por intentos fallidos hasta " + Formatos.fechaHora(f.bloqueadoHasta()));
                yield etiqueta;
            }
        };
    }

    private List<Accion> acciones(Fila f) {
        boolean yo = f.idUsuario().equals(usuarioActual.idUsuario());
        boolean deshabilitado = f.estado() == EstadoCuenta.DESHABILITADO;
        List<Accion> botones = new ArrayList<>();
        if (!yo) {
            botones.add(Accion.de(VaadinIcon.USER_STAR, "Cambiar rol", () -> cambiarRol(f)));
        }
        if (f.estado() == EstadoCuenta.BLOQUEADO) {
            botones.add(Accion.de(VaadinIcon.UNLOCK, "Desbloquear", () -> {
                usuarios.desbloquear(f.idUsuario(), usuarioActual.idUsuario());
                Ui.exito(f.correo() + " ya puede iniciar sesión");
                refrescar();
            }));
        }
        if (!yo && f.verificacionEnDosPasos()) {
            // V28: perdio el celular -> se le quita y la vuelve a activar desde Mi cuenta
            botones.add(Accion.de(VaadinIcon.MOBILE, "Quitar verificación en dos pasos", () -> Ui.confirmar(
                    "Quitar la verificación en dos pasos de " + f.correo(),
                    "Úsalo si perdió o cambió su celular. Entrará solo con su contraseña hasta que la vuelva a activar "
                            + "desde Mi cuenta. Queda en la bitácora.", "Quitar", () -> {
                        mfa.quitar(usuarioActual.idUsuario(), f.idUsuario());
                        Ui.exito("Verificación en dos pasos quitada a " + f.correo());
                        refrescar();
                    })));
        }
        if (!deshabilitado) {
            botones.add(Accion.de(VaadinIcon.ENVELOPE, "Reenviar enlace de contraseña", () -> Ui.confirmar(
                    "Reenviar enlace a " + f.correo(),
                    "Le llegará un correo con un enlace nuevo para crear su contraseña. "
                            + "Los enlaces anteriores dejan de servir.", "Enviar enlace", () -> {
                        usuarios.reenviarEnlace(f.idUsuario(), usuarioActual.idUsuario());
                        Ui.exito("Enlace enviado a " + f.correo());
                    })));
        }
        if (!yo) {
            botones.add(deshabilitado
                    ? Accion.de(VaadinIcon.CHECK, "Habilitar", () -> {
                        usuarios.habilitar(f.idUsuario(), usuarioActual.idUsuario());
                        Ui.exito("Cuenta habilitada");
                        refrescar();
                    })
                    : Accion.de(VaadinIcon.BAN, "Deshabilitar", () -> Ui.confirmar("Deshabilitar a " + f.correo(),
                            f.nombre() + " no podrá iniciar sesión hasta que lo habilites de nuevo.", "Deshabilitar", () -> {
                                usuarios.deshabilitar(f.idUsuario(), usuarioActual.idUsuario());
                                Ui.exito("Cuenta deshabilitada");
                                refrescar();
                            })));
            botones.add(Accion.de(VaadinIcon.TRASH, "Eliminar", () -> Ui.confirmar("Eliminar a " + f.correo(),
                    "Si " + f.nombre() + " no tiene historial en el sistema, se borra y no se puede deshacer. "
                            + "Si tiene historial (pedidos, diseños, compras, etc.), se deshabilita en vez de borrarse.",
                    "Eliminar", () -> {
                        Eliminacion resultado = usuarios.eliminar(f.idUsuario(), usuarioActual.idUsuario());
                        if (resultado.eliminado()) {
                            Ui.exito(resultado.mensaje());
                        } else {
                            Ui.aviso(resultado.mensaje());
                        }
                        refrescar();
                    })));
        }
        return botones;
    }

    // ------------------------------------------------------------------ dialogos

    /** Selector de rol (sin Cliente) que muestra el area que le corresponde. */
    private Select<Integer> selectorDeRol() {
        Map<Integer, RolAsignable> roles = usuarios.rolesAsignables().stream()
                .collect(Collectors.toMap(RolAsignable::idRol, Function.identity(), (a, b) -> a, java.util.LinkedHashMap::new));
        Select<Integer> rol = new Select<>();
        rol.setLabel("Rol");
        rol.setItems(roles.keySet());
        rol.setItemLabelGenerator(id -> roles.get(id).nombre() + " · área " + roles.get(id).area());
        rol.setWidthFull();
        return rol;
    }

    private void agregar() {
        EmailField correo = new EmailField("Correo electrónico");
        correo.setHelperText("Con este correo va a iniciar sesión. Ahí le llega la invitación.");
        TextField nombre = new TextField("Nombre");
        Select<Integer> rol = selectorDeRol();
        rol.setHelperText("El área del empleado sale del rol.");

        FormularioDto<NuevoUsuario> binder = new FormularioDto<>(NuevoUsuario.class);
        binder.enlazar(correo, "correo");
        binder.enlazar(nombre, "nombre");
        binder.enlazar(rol, "idRol");

        FormLayout form = new FormLayout(correo, nombre, rol);
        Ui.columnas(form, 1);
        Ui.dialogo("Agregar usuario", form, "Crear y enviar invitación", () -> {
            Fila creado = usuarios.crear(binder.writeRecord(), usuarioActual.idUsuario());
            Ui.exito("Usuario creado. Se envió la invitación a " + creado.correo());
            refrescar();
        }).addClassName("dialogo-angosto");
    }

    private void cambiarRol(Fila f) {
        Select<Integer> rol = selectorDeRol();
        rol.setValue(f.idRol());
        rol.setHelperText("Al cambiar el rol cambia también su área. El cambio se aplica la próxima vez que inicie sesión.");
        Ui.dialogo("Cambiar rol · " + f.correo(), rol, "Guardar rol", () -> {
            if (rol.getValue() == null) {
                rol.setInvalid(true);
                throw Ui.incompleto();
            }
            Fila actualizado = usuarios.cambiarRol(f.idUsuario(), rol.getValue(), usuarioActual.idUsuario());
            Ui.exito(actualizado.correo() + " ahora es " + actualizado.rol() + " (área " + actualizado.area() + ")");
            refrescar();
        }).addClassName("dialogo-angosto");
    }
}
