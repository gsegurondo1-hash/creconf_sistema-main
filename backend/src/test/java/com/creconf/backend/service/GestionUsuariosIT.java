package com.creconf.backend.service;

import com.creconf.backend.BuzonDePrueba;
import com.creconf.backend.IntegracionBase;
import com.creconf.backend.RelojDePrueba;
import com.creconf.backend.dto.GestionUsuarios.Eliminacion;
import com.creconf.backend.dto.GestionUsuarios.EstadoCuenta;
import com.creconf.backend.dto.GestionUsuarios.Fila;
import com.creconf.backend.dto.GestionUsuarios.NuevoUsuario;
import com.creconf.backend.dto.GestionUsuarios.RolAsignable;
import com.creconf.backend.exception.DuplicadoException;
import com.creconf.backend.exception.ReglaDeNegocioException;
import com.creconf.backend.repository.UsuarioRepository;
import com.creconf.backend.seguridad.CreconfUserDetailsService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Etapa 4: administracion de usuarios (solo el Administrador). */
class GestionUsuariosIT extends IntegracionBase {

    private static final String ADMIN = "admin@creconf.com";
    private static final String NUEVO = "maria.lopez@creconf.com";

    @Autowired GestionUsuariosService gestion;
    @Autowired RecuperacionService recuperacion;
    @Autowired AccesoService accesoService;
    @Autowired UsuarioRepository usuarioRepository;
    @Autowired CreconfUserDetailsService userDetailsService;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired BuzonDePrueba buzon;
    @Autowired RelojDePrueba reloj;
    @PersistenceContext EntityManager em;

    private DaoAuthenticationProvider login;
    private Integer admin;

    @BeforeEach
    void preparar() {
        buzon.vaciar();
        login = new DaoAuthenticationProvider(passwordEncoder);
        login.setUserDetailsService(userDetailsService);
        admin = idUsuarioPorEmail(ADMIN);
    }

    @AfterEach
    void limpiar() {
        reloj.restablecer();
        buzon.vaciar();
    }

    private boolean entra(String correo, String clave) {
        return login.authenticate(new UsernamePasswordAuthenticationToken(correo, clave)).isAuthenticated();
    }

    private Integer idRol(String nombre) {
        return jdbc.queryForObject("SELECT id_rol FROM rol WHERE nombre = ?", Integer.class, nombre);
    }

    private Fila crear(String correo, String nombre, String rol) {
        return gestion.crear(new NuevoUsuario(correo, nombre, idRol(rol)), admin);
    }

    private Map<String, Object> enBase(String correo) {
        em.flush();
        return jdbc.queryForMap("""
                SELECT u.habilitado, r.nombre AS rol, e.area_responsable AS area, e.habilitado AS empleado_habilitado,
                       u.intentos_fallidos, u.bloqueado_hasta
                FROM usuario u JOIN rol r ON r.id_rol = u.id_rol LEFT JOIN empleado e ON e.id_usuario = u.id_usuario
                WHERE u.email = ?""", correo);
    }

    private int cuantos(String tabla, String correo) {
        em.flush();
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + tabla + " t JOIN usuario u ON u.id_usuario = t.id_usuario "
                + "WHERE u.email = ?", Integer.class, correo);
    }

    private List<String> eventosSobre(Integer idUsuario) {
        em.flush();
        return jdbc.queryForList("""
                SELECT datos_nuevos ->> 'mensaje' FROM bitacora
                WHERE accion = 'SEGURIDAD' AND registro_afectado = ? ORDER BY id_bitacora""", String.class, idUsuario);
    }

    private Fila filaDe(String correo) {
        return gestion.listar(correo).stream().filter(f -> f.correo().equals(correo)).findFirst().orElseThrow();
    }

    // ------------------------------------------------------------------ lista

    @Test
    void listaConRolAreaEstadoYBusquedaPorCorreoONombre() {
        assertThat(gestion.listar(null)).extracting(Fila::correo, Fila::rol, Fila::area, Fila::estado)
                .contains(
                        org.assertj.core.groups.Tuple.tuple(ADMIN, "Administrador", "Gerencia", EstadoCuenta.ACTIVO),
                        org.assertj.core.groups.Tuple.tuple(DISENO, "Diseñador", "Diseño", EstadoCuenta.ACTIVO));

        assertThat(gestion.listar("ALMACEN@")).extracting(Fila::correo).containsExactly(ALMACEN);
        assertThat(gestion.listar("  diseñ ")).extracting(Fila::correo).containsExactly(DISENO); // por nombre
        assertThat(gestion.listar("no-hay-nadie-asi")).isEmpty();
    }

    @Test
    void elEstadoDistingueActivoDeshabilitadoYBloqueado() {
        for (int i = 0; i < 5; i++) {
            accesoService.registrarLoginFallido(VENTAS);
        }
        gestion.deshabilitar(idUsuarioPorEmail(ALMACEN), admin);

        assertThat(filaDe(VENTAS).estado()).isEqualTo(EstadoCuenta.BLOQUEADO);
        assertThat(filaDe(VENTAS).bloqueadoHasta()).isNotNull();
        assertThat(filaDe(ALMACEN).estado()).isEqualTo(EstadoCuenta.DESHABILITADO);
        assertThat(filaDe(DISENO).estado()).isEqualTo(EstadoCuenta.ACTIVO);

        reloj.adelantar(Duration.ofMinutes(16)); // el bloqueo vence solo
        assertThat(filaDe(VENTAS).estado()).isEqualTo(EstadoCuenta.ACTIVO);
    }

    @Test
    void losRolesAsignablesNoIncluyenCliente_yTraenSuArea() {
        assertThat(gestion.rolesAsignables()).extracting(RolAsignable::nombre, RolAsignable::area)
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple("Administrador", "Gerencia"),
                        org.assertj.core.groups.Tuple.tuple("Asesor", "Ventas"),
                        org.assertj.core.groups.Tuple.tuple("Diseñador", "Diseño"),
                        org.assertj.core.groups.Tuple.tuple("Producción", "Producción"),
                        org.assertj.core.groups.Tuple.tuple("Almacén", "Almacén"),
                        org.assertj.core.groups.Tuple.tuple("Coordinador de listas", "Coordinación de listas"));
    }

    // ------------------------------------------------------------------ alta

    @Test
    void agregarUsuario_creaUsuarioYEmpleadoConElAreaDelRol_yEnviaLaInvitacion() {
        Fila creado = crear("Maria.Lopez@Creconf.com", " María López ", "Diseñador");

        assertThat(creado.correo()).isEqualTo(NUEVO); // normalizado
        assertThat(creado.nombre()).isEqualTo("María López");
        assertThat(creado.estado()).isEqualTo(EstadoCuenta.ACTIVO);
        assertThat(enBase(NUEVO)).containsEntry("rol", "Diseñador").containsEntry("area", "Diseño")
                .containsEntry("habilitado", true).containsEntry("empleado_habilitado", true);

        // La invitacion llega al correo nuevo, con su enlace
        assertThat(buzon.mensajes()).hasSize(1);
        assertThat(buzon.ultimo().para()).isEqualTo(NUEVO);
        assertThat(buzon.ultimo().asunto()).contains("crea tu contraseña");
        String token = buzon.ultimo().token();

        // Nadie conoce una contraseña hasta que la persona la crea
        assertThatThrownBy(() -> entra(NUEVO, "")).isInstanceOf(BadCredentialsException.class);
        recuperacion.restablecer(token, "ClaveDeMaria1");
        assertThat(entra(NUEVO, "ClaveDeMaria1")).isTrue();
        assertThat(eventosSobre(creado.idUsuario())).containsExactly(
                "Usuario creado con rol Diseñador (invitación enviada)",
                "Contraseña creada con el enlace de invitación");
    }

    @Test
    void laInvitacionVale48Horas() {
        crear(NUEVO, "María López", "Asesor");
        String token = buzon.ultimo().token();

        reloj.adelantar(Duration.ofHours(47));
        assertThat(recuperacion.enlaceVigente(token)).isTrue();
        reloj.adelantar(Duration.ofHours(2));
        assertThat(recuperacion.enlaceVigente(token)).isFalse();
    }

    @Test
    void correoRepetido_errorClaro_sinDistinguirMayusculas() {
        assertThatThrownBy(() -> crear("Ventas@CRECONF.com", "Otra Persona", "Asesor"))
                .isInstanceOf(DuplicadoException.class)
                .hasMessage("Ya existe un usuario con el correo ventas@creconf.com");
        assertThat(buzon.mensajes()).isEmpty();
    }

    @Test
    void noSePuedeCrearConRolCliente_niConDatosInvalidos() {
        assertThatThrownBy(() -> crear(NUEVO, "María", "Cliente"))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("Cliente");
        assertThatThrownBy(() -> crear("no-es-un-correo", "María", "Asesor"))
                .isInstanceOf(ConstraintViolationException.class);
        assertThatThrownBy(() -> crear(NUEVO, " ", "Asesor"))
                .isInstanceOf(ConstraintViolationException.class);
    }

    @Test
    void siLaInvitacionNoSePuedeEnviar_elAdministradorSeEntera() {
        buzon.fallar(true);
        assertThatThrownBy(() -> crear(NUEVO, "María López", "Asesor"))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("No se pudo enviar el correo");
    }

    @Test
    void soloUnAdministradorActivoPuedeGestionar() {
        Integer ventas = idUsuarioPorEmail(VENTAS);
        assertThatThrownBy(() -> gestion.crear(new NuevoUsuario(NUEVO, "María", idRol("Asesor")), ventas))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessage("Solo un Administrador puede gestionar usuarios");
        assertThatThrownBy(() -> gestion.deshabilitar(idUsuarioPorEmail(ALMACEN), ventas))
                .isInstanceOf(ReglaDeNegocioException.class);
        assertThatThrownBy(() -> gestion.cambiarRol(ventas, idRol("Administrador"), ventas))
                .isInstanceOf(ReglaDeNegocioException.class);
    }

    // ------------------------------------------------------------------ cambiar rol

    @Test
    void cambiarRol_cambiaTambienElAreaDelEmpleado() {
        Integer almacen = idUsuarioPorEmail(ALMACEN);
        Fila despues = gestion.cambiarRol(almacen, idRol("Producción"), admin);

        assertThat(despues.rol()).isEqualTo("Producción");
        assertThat(despues.area()).isEqualTo("Producción");
        assertThat(enBase(ALMACEN)).containsEntry("rol", "Producción").containsEntry("area", "Producción");
        // Con el rol nuevo entra con otros permisos
        assertThat(userDetailsService.loadUserByUsername(ALMACEN).getAuthorities())
                .extracting("authority").containsExactly("ROLE_PRODUCCION");
        assertThat(eventosSobre(almacen)).containsExactly("Rol cambiado de Almacén a Producción");
    }

    @Test
    void cambiarRol_noAceptaCliente() {
        assertThatThrownBy(() -> gestion.cambiarRol(idUsuarioPorEmail(ALMACEN), idRol("Cliente"), admin))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("Cliente");
    }

    // ------------------------------------------------------------------ protecciones del administrador

    @Test
    void elAdministradorNoPuedeDeshabilitarseEliminarseNiQuitarseElRol() {
        assertThatThrownBy(() -> gestion.deshabilitar(admin, admin))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessage("No puedes deshabilitar tu propia cuenta");
        assertThatThrownBy(() -> gestion.eliminar(admin, admin))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessage("No puedes eliminar tu propia cuenta");
        assertThatThrownBy(() -> gestion.cambiarRol(admin, idRol("Asesor"), admin))
                .isInstanceOf(ReglaDeNegocioException.class)
                .hasMessage("No puedes quitarte el rol de Administrador a ti mismo");

        assertThat(enBase(ADMIN)).containsEntry("rol", "Administrador").containsEntry("habilitado", true);
    }

    @Test
    void conDosAdministradores_unoPuedeQuitarAlOtro_peroSiempreQuedaUnoActivo() {
        Integer segundo = crear("gerente@creconf.com", "Segundo Gerente", "Administrador").idUsuario();
        em.flush();
        assertThat(usuarioRepository.contarOtrosAdministradoresActivos(admin)).isEqualTo(1);

        gestion.deshabilitar(admin, segundo); // permitido: queda "segundo"

        // Un administrador deshabilitado ya no puede gestionar
        assertThatThrownBy(() -> gestion.habilitar(admin, admin))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessage("Solo un Administrador puede gestionar usuarios");

        // "segundo" es ahora el unico activo: no puede dejar al sistema sin administrador
        em.flush();
        assertThat(usuarioRepository.contarOtrosAdministradoresActivos(segundo)).isZero();
        assertThatThrownBy(() -> gestion.deshabilitar(segundo, segundo)).isInstanceOf(ReglaDeNegocioException.class);
        assertThatThrownBy(() -> gestion.eliminar(segundo, segundo)).isInstanceOf(ReglaDeNegocioException.class);
        assertThatThrownBy(() -> gestion.cambiarRol(segundo, idRol("Asesor"), segundo))
                .isInstanceOf(ReglaDeNegocioException.class);

        em.flush();
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM usuario u JOIN rol r ON r.id_rol = u.id_rol
                WHERE r.nombre = 'Administrador' AND u.habilitado""", Integer.class)).isEqualTo(1);
    }

    @Test
    void unAdministradorConSuEmpleadoDeshabilitadoNoCuentaComoActivo_niPuedeGestionar() {
        Integer segundo = crear("gerente@creconf.com", "Segundo Gerente", "Administrador").idUsuario();
        em.flush();
        jdbc.update("UPDATE empleado SET habilitado = FALSE WHERE id_usuario = ?", segundo);
        em.clear();

        assertThat(usuarioRepository.contarOtrosAdministradoresActivos(admin)).isZero();
        assertThatThrownBy(() -> gestion.deshabilitar(admin, segundo))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessage("Solo un Administrador puede gestionar usuarios");
    }

    // ------------------------------------------------------------------ desbloquear y reenviar

    @Test
    void desbloquear_quitaElBloqueoYElContador() {
        for (int i = 0; i < 5; i++) {
            accesoService.registrarLoginFallido(VENTAS);
        }
        assertThatThrownBy(() -> entra(VENTAS, "Ventas123")).isInstanceOf(LockedException.class);

        Fila despues = gestion.desbloquear(idUsuarioPorEmail(VENTAS), admin);

        assertThat(despues.estado()).isEqualTo(EstadoCuenta.ACTIVO);
        assertThat(entra(VENTAS, "Ventas123")).isTrue();
        assertThat(enBase(VENTAS)).containsEntry("intentos_fallidos", 0).containsEntry("bloqueado_hasta", null);
        assertThat(eventosSobre(idUsuarioPorEmail(VENTAS))).contains("Cuenta desbloqueada por el administrador");
    }

    @Test
    void reenviarEnlace_mandaUnoNuevoEInvalidaElAnterior() {
        Fila creado = crear(NUEVO, "María López", "Asesor");
        String primero = buzon.ultimo().token();

        gestion.reenviarEnlace(creado.idUsuario(), admin);

        assertThat(buzon.mensajes()).hasSize(2);
        String segundo = buzon.ultimo().token();
        assertThat(segundo).isNotEqualTo(primero);
        assertThat(recuperacion.enlaceVigente(primero)).isFalse();
        assertThat(recuperacion.enlaceVigente(segundo)).isTrue();
        assertThat(eventosSobre(creado.idUsuario())).contains("Enlace de contraseña enviado por el administrador");
    }

    @Test
    void reenviarEnlace_noCuentaParaElLimitePorHoraDeLaPersona_yNoSeEnviaADeshabilitados() {
        Integer ventas = idUsuarioPorEmail(VENTAS);
        for (int i = 0; i < 4; i++) {
            gestion.reenviarEnlace(ventas, admin);
        }
        recuperacion.solicitar(VENTAS); // la persona todavia puede pedir el suyo
        assertThat(buzon.mensajes()).hasSize(5);

        gestion.deshabilitar(ventas, admin);
        assertThatThrownBy(() -> gestion.reenviarEnlace(ventas, admin))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("deshabilitada");
    }

    // ------------------------------------------------------------------ deshabilitar y eliminar

    @Test
    void deshabilitarYHabilitar_cambianUsuarioYEmpleado() {
        Integer almacen = idUsuarioPorEmail(ALMACEN);

        assertThat(gestion.deshabilitar(almacen, admin).estado()).isEqualTo(EstadoCuenta.DESHABILITADO);
        assertThat(enBase(ALMACEN)).containsEntry("habilitado", false).containsEntry("empleado_habilitado", false);
        assertThatThrownBy(() -> entra(ALMACEN, "Almacen123")).isInstanceOf(DisabledException.class);

        assertThat(gestion.habilitar(almacen, admin).estado()).isEqualTo(EstadoCuenta.ACTIVO);
        assertThat(entra(ALMACEN, "Almacen123")).isTrue();
        assertThat(eventosSobre(almacen)).containsExactly(
                "Cuenta deshabilitada por el administrador", "Cuenta habilitada por el administrador");
    }

    @Test
    void eliminarConHistorial_deshabilitaEnVezDeBorrar_yExplicaPorQue() {
        pedidoNuevo(3); // Ventas es el asesor de este pedido
        Integer ventas = idUsuarioPorEmail(VENTAS);

        Eliminacion resultado = gestion.eliminar(ventas, admin);

        assertThat(resultado.eliminado()).isFalse();
        assertThat(resultado.mensaje()).contains(VENTAS, "tiene historial", "pedido(s)", "se deshabilitó en vez de borrarse");
        assertThat(enBase(VENTAS)).containsEntry("habilitado", false).containsEntry("empleado_habilitado", false);
        assertThatThrownBy(() -> entra(VENTAS, "Ventas123")).isInstanceOf(DisabledException.class);
        assertThat(eventosSobre(ventas)).contains("Cuenta deshabilitada en vez de eliminada (tiene historial)");
    }

    @Test
    void eliminarSinHistorial_borraUsuarioEmpleadoYEnlaces() {
        Fila creado = crear(NUEVO, "María López", "Asesor");
        assertThat(cuantos("empleado", NUEVO)).isEqualTo(1);
        assertThat(cuantos("token_restablecimiento", NUEVO)).isEqualTo(1);

        Eliminacion resultado = gestion.eliminar(creado.idUsuario(), admin);

        assertThat(resultado.eliminado()).isTrue();
        assertThat(resultado.mensaje()).isEqualTo(NUEVO + " no tenía historial y se eliminó.");
        em.flush();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM usuario WHERE email = ?", Integer.class, NUEVO)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM empleado WHERE id_usuario = ?", Integer.class,
                creado.idUsuario())).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM token_restablecimiento WHERE id_usuario = ?",
                Integer.class, creado.idUsuario())).isZero();
        assertThat(eventosSobre(creado.idUsuario())).contains("Usuario eliminado (no tenía historial)");
        // El correo queda libre para volver a usarse
        assertThat(crear(NUEVO, "María López", "Asesor").correo()).isEqualTo(NUEVO);
    }

    @Test
    void unLoginFallidoOPedirElEnlaceNoCuentanComoHistorial_peroHaberEntradoSi() {
        Fila creado = crear(NUEVO, "María López", "Asesor");
        accesoService.registrarLoginFallido(NUEVO);
        recuperacion.solicitar(NUEVO);
        String token = buzon.ultimo().token();
        em.flush();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM bitacora WHERE id_usuario = ?", Integer.class,
                creado.idUsuario())).isZero();

        // En cuanto la persona crea su contraseña ya actuo en el sistema: tiene historial
        recuperacion.restablecer(token, "ClaveDeMaria1");
        Eliminacion resultado = gestion.eliminar(creado.idUsuario(), admin);
        assertThat(resultado.eliminado()).isFalse();
        assertThat(resultado.mensaje()).contains("acción(es) en la bitácora");
    }
}
