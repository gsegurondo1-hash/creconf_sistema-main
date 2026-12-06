package com.creconf.backend.service.impl;

import com.creconf.backend.dto.GestionUsuarios.Eliminacion;
import com.creconf.backend.dto.GestionUsuarios.EstadoCuenta;
import com.creconf.backend.dto.GestionUsuarios.Fila;
import com.creconf.backend.dto.GestionUsuarios.NuevoUsuario;
import com.creconf.backend.dto.GestionUsuarios.RolAsignable;
import com.creconf.backend.dto.Usuarios;
import com.creconf.backend.entity.Empleado;
import com.creconf.backend.entity.Rol;
import com.creconf.backend.entity.Usuario;
import com.creconf.backend.exception.DuplicadoException;
import com.creconf.backend.exception.RecursoNoEncontradoException;
import com.creconf.backend.exception.ReglaDeNegocioException;
import com.creconf.backend.repository.EmpleadoRepository;
import com.creconf.backend.repository.RolRepository;
import com.creconf.backend.repository.TokenRestablecimientoRepository;
import com.creconf.backend.repository.UsuarioRepository;
import com.creconf.backend.seguridad.AreaPorRol;
import com.creconf.backend.seguridad.Roles;
import com.creconf.backend.service.BitacoraService;
import com.creconf.backend.service.GestionUsuariosService;
import com.creconf.backend.service.RecuperacionService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

@Service
@Validated
@RequiredArgsConstructor
@Transactional
public class GestionUsuariosServiceImpl implements GestionUsuariosService {

    private static final String TIPO_CONTRATO_POR_DEFECTO = "Indefinido";
    private static final SecureRandom AZAR = new SecureRandom();

    /** Todo lo que apunta a un usuario o a su fila de empleado: eso es su "historial". */
    private static final List<Historial> HISTORIAL = List.of(
            new Historial("pedido(s)", "pedido", "id_asesor", true),
            new Historial("cotización(es)", "cotizacion", "id_asesor", true),
            new Historial("diseño(s)", "diseno", "id_disenador", true),
            new Historial("etapa(s) de producción", "seguimiento_produccion", "id_empleado_responsable", true),
            new Historial("reposición(es)", "reposicion", "id_empleado_reporta", true),
            new Historial("compra(s)", "compra", "registrado_por", false),
            new Historial("pago(s) registrado(s)", "pago", "id_usuario_registro", false),
            new Historial("pago(s) verificado(s)", "pago", "id_usuario_verificacion", false),
            new Historial("movimiento(s) de inventario", "movimiento_inventario", "id_usuario_solicitante", false),
            new Historial("despacho(s)", "despacho_agenda", "id_usuario_registra", false),
            new Historial("cliente(s) vinculado(s)", "cliente", "id_usuario", false),
            new Historial("acción(es) en la bitácora", "bitacora", "id_usuario", false));

    private final UsuarioRepository usuarioRepository;
    private final EmpleadoRepository empleadoRepository;
    private final RolRepository rolRepository;
    private final TokenRestablecimientoRepository tokenRepository;
    private final RecuperacionService recuperacionService;
    private final BitacoraService bitacoraService;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;
    /** V29: avisa a la aplicacion web que cierre las sesiones de la cuenta cambiada. */
    private final org.springframework.context.ApplicationEventPublisher eventos;

    @PersistenceContext
    private EntityManager entityManager;

    // ------------------------------------------------------------------ consultas

    @Override
    @Transactional(readOnly = true)
    public List<Fila> listar(String busqueda) {
        String buscado = busqueda == null ? "" : busqueda.trim().toLowerCase(Locale.ROOT);
        OffsetDateTime ahora = OffsetDateTime.now(clock);
        return usuarioRepository.findAll(Sort.by("idUsuario")).stream()
                .filter(u -> buscado.isEmpty()
                        || u.getEmail().toLowerCase(Locale.ROOT).contains(buscado)
                        || u.getNombre().toLowerCase(Locale.ROOT).contains(buscado))
                .map(u -> fila(u, empleadoRepository.findByUsuario_IdUsuario(u.getIdUsuario()), ahora))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<RolAsignable> rolesAsignables() {
        return rolRepository.findAll(Sort.by("idRol")).stream()
                .filter(r -> AreaPorRol.puedeIniciarSesion(r.getNombre()))
                .map(r -> new RolAsignable(r.getIdRol(), r.getNombre(),
                        AreaPorRol.deNombreRolBd(r.getNombre()).orElseThrow()))
                .toList();
    }

    // ------------------------------------------------------------------ alta

    @Override
    public Fila crear(NuevoUsuario nuevo, Integer idAdmin) {
        exigirAdministrador(idAdmin);
        Rol rol = rolAsignable(nuevo.idRol());
        String correo = Usuarios.normalizarCorreo(nuevo.correo());
        if (usuarioRepository.existeCorreo(correo)) {
            throw new DuplicadoException("Ya existe un usuario con el correo " + correo);
        }

        Usuario usuario = usuarioRepository.save(Usuario.builder()
                .rol(rol)
                .username(usernameLibre(correo))
                .nombre(nuevo.nombre().trim())
                .email(correo)
                // Nadie conoce esta contraseña: la persona crea la suya con la invitacion.
                .password(passwordEncoder.encode(alAzar()))
                .habilitado(true)
                .build());
        Empleado empleado = empleadoRepository.save(Empleado.builder()
                .usuario(usuario)
                .tipoContrato(TIPO_CONTRATO_POR_DEFECTO)
                .areaResponsable(area(rol))
                .habilitado(true)
                .build());

        // Si el correo no sale, la excepcion deshace el alta completa.
        recuperacionService.enviarInvitacion(usuario.getIdUsuario());
        registrar(idAdmin, usuario, "Usuario creado con rol " + rol.getNombre() + " (invitación enviada)",
                Map.of("rol", rol.getNombre(), "area", empleado.getAreaResponsable()));
        return fila(usuario, Optional.of(empleado), OffsetDateTime.now(clock));
    }

    // ------------------------------------------------------------------ cambios

    @Override
    public Fila cambiarRol(Integer idUsuario, Integer idRol, Integer idAdmin) {
        eventos.publishEvent(new com.creconf.backend.seguridad.CuentaCambiada(idUsuario, "rol cambiado"));
        exigirAdministrador(idAdmin);
        Usuario usuario = obtener(idUsuario);
        Rol nuevo = rolAsignable(idRol);
        Rol anterior = usuario.getRol();
        Optional<Empleado> empleado = empleadoRepository.findByUsuario_IdUsuario(idUsuario);
        if (anterior.getIdRol().equals(nuevo.getIdRol())) {
            return fila(usuario, empleado, OffsetDateTime.now(clock));
        }
        if (esAdministrador(anterior)) {
            if (idUsuario.equals(idAdmin)) {
                throw new ReglaDeNegocioException("No puedes quitarte el rol de Administrador a ti mismo");
            }
            exigirQueQuedeOtroAdministrador(usuario, "cambiarle el rol");
        }

        usuario.setRol(nuevo);
        usuarioRepository.save(usuario);
        Empleado actualizado = empleado.orElseGet(() -> Empleado.builder()
                .usuario(usuario).tipoContrato(TIPO_CONTRATO_POR_DEFECTO).habilitado(true).build());
        String areaAnterior = actualizado.getAreaResponsable();
        actualizado.setAreaResponsable(area(nuevo));
        empleadoRepository.save(actualizado);

        Map<String, Object> detalle = new LinkedHashMap<>();
        detalle.put("rol_anterior", anterior.getNombre());
        detalle.put("rol_nuevo", nuevo.getNombre());
        detalle.put("area_anterior", areaAnterior == null ? "" : areaAnterior);
        detalle.put("area_nueva", actualizado.getAreaResponsable());
        registrar(idAdmin, usuario, "Rol cambiado de " + anterior.getNombre() + " a " + nuevo.getNombre(), detalle);
        return fila(usuario, Optional.of(actualizado), OffsetDateTime.now(clock));
    }

    @Override
    public Fila desbloquear(Integer idUsuario, Integer idAdmin) {
        exigirAdministrador(idAdmin);
        Usuario usuario = obtener(idUsuario);
        usuario.setBloqueadoHasta(null);
        usuario.setIntentosFallidos(0);
        usuarioRepository.save(usuario);
        registrar(idAdmin, usuario, "Cuenta desbloqueada por el administrador", Map.of());
        return fila(usuario);
    }

    @Override
    public void reenviarEnlace(Integer idUsuario, Integer idAdmin) {
        exigirAdministrador(idAdmin);
        Usuario usuario = obtener(idUsuario);
        if (fila(usuario).estado() == EstadoCuenta.DESHABILITADO) {
            throw new ReglaDeNegocioException("La cuenta está deshabilitada. Habilítala antes de enviarle el enlace.");
        }
        recuperacionService.enviarInvitacion(idUsuario);
        registrar(idAdmin, usuario, "Enlace de contraseña enviado por el administrador", Map.of());
    }

    @Override
    public Fila deshabilitar(Integer idUsuario, Integer idAdmin) {
        eventos.publishEvent(new com.creconf.backend.seguridad.CuentaCambiada(idUsuario, "cuenta deshabilitada"));
        exigirAdministrador(idAdmin);
        Usuario usuario = obtener(idUsuario);
        if (idUsuario.equals(idAdmin)) {
            throw new ReglaDeNegocioException("No puedes deshabilitar tu propia cuenta");
        }
        exigirQueQuedeOtroAdministrador(usuario, "deshabilitarlo");
        cambiarHabilitado(usuario, false);
        registrar(idAdmin, usuario, "Cuenta deshabilitada por el administrador", Map.of());
        return fila(usuario);
    }

    @Override
    public Fila habilitar(Integer idUsuario, Integer idAdmin) {
        exigirAdministrador(idAdmin);
        Usuario usuario = obtener(idUsuario);
        cambiarHabilitado(usuario, true);
        registrar(idAdmin, usuario, "Cuenta habilitada por el administrador", Map.of());
        return fila(usuario);
    }

    // ------------------------------------------------------------------ baja

    @Override
    public Eliminacion eliminar(Integer idUsuario, Integer idAdmin) {
        eventos.publishEvent(new com.creconf.backend.seguridad.CuentaCambiada(idUsuario, "cuenta eliminada o deshabilitada"));
        exigirAdministrador(idAdmin);
        Usuario usuario = obtener(idUsuario);
        if (idUsuario.equals(idAdmin)) {
            throw new ReglaDeNegocioException("No puedes eliminar tu propia cuenta");
        }
        exigirQueQuedeOtroAdministrador(usuario, "eliminarlo");

        List<String> historial = historialDe(usuario);
        if (!historial.isEmpty()) {
            cambiarHabilitado(usuario, false);
            String resumen = String.join(", ", historial);
            registrar(idAdmin, usuario, "Cuenta deshabilitada en vez de eliminada (tiene historial)",
                    Map.of("historial", resumen));
            return new Eliminacion(false, usuario.getEmail() + " tiene historial en el sistema (" + resumen
                    + "). Para no perder ese registro, la cuenta se deshabilitó en vez de borrarse: ya no puede iniciar sesión.");
        }

        String correo = usuario.getEmail();
        Map<String, Object> detalle = Map.of("correo", correo, "nombre", usuario.getNombre(),
                "rol", usuario.getRol().getNombre());
        tokenRepository.deleteAll(tokenRepository.findByUsuario_IdUsuario(idUsuario));
        empleadoRepository.findByUsuario_IdUsuario(idUsuario).ifPresent(empleadoRepository::delete);
        usuarioRepository.delete(usuario);
        usuarioRepository.flush();
        bitacoraService.registrarSeguridad(idAdmin, idUsuario, "Usuario eliminado (no tenía historial)", detalle);
        return new Eliminacion(true, correo + " no tenía historial y se eliminó.");
    }

    /** Vacia si no tiene historial; si tiene, una entrada por tipo: "3 pedidos", "1 compra"... */
    private List<String> historialDe(Usuario usuario) {
        entityManager.flush();
        Integer idEmpleado = empleadoRepository.findByUsuario_IdUsuario(usuario.getIdUsuario())
                .map(Empleado::getIdEmpleado).orElse(-1);
        List<String> encontrado = new ArrayList<>();
        for (Historial h : HISTORIAL) {
            long cuantos = ((Number) entityManager.createNativeQuery(
                            "SELECT COUNT(*) FROM " + h.tabla() + " WHERE " + h.columna() + " = :id")
                    .setParameter("id", h.porEmpleado() ? idEmpleado : usuario.getIdUsuario())
                    .getSingleResult()).longValue();
            if (cuantos > 0) {
                encontrado.add(cuantos + " " + h.que());
            }
        }
        return encontrado;
    }

    /** Una tabla que apunta al usuario (o a su empleado). Los nombres son constantes del codigo, nunca datos del usuario. */
    private record Historial(String que, String tabla, String columna, boolean porEmpleado) {
    }

    // ------------------------------------------------------------------ reglas

    /** Quien hace la operacion debe ser un Administrador activo. */
    private void exigirAdministrador(Integer idAdmin) {
        Usuario admin = usuarioRepository.findById(idAdmin).orElse(null);
        if (admin == null || !esAdministrador(admin.getRol()) || fila(admin).estado() == EstadoCuenta.DESHABILITADO) {
            throw new ReglaDeNegocioException("Solo un Administrador puede gestionar usuarios");
        }
    }

    /** Si el usuario es un Administrador activo, debe haber al menos otro. */
    private void exigirQueQuedeOtroAdministrador(Usuario usuario, String accion) {
        boolean administradorActivo = esAdministrador(usuario.getRol())
                && fila(usuario).estado() != EstadoCuenta.DESHABILITADO;
        if (administradorActivo && usuarioRepository.contarOtrosAdministradoresActivos(usuario.getIdUsuario()) == 0) {
            throw new ReglaDeNegocioException(usuario.getEmail() + " es el único Administrador activo: no se puede "
                    + accion + ". Siempre debe quedar al menos un Administrador activo.");
        }
    }

    private static boolean esAdministrador(Rol rol) {
        return Roles.ADMINISTRADOR.equals(Roles.desdeNombreBd(rol.getNombre()));
    }

    private Rol rolAsignable(Integer idRol) {
        Rol rol = rolRepository.findById(idRol)
                .orElseThrow(() -> new RecursoNoEncontradoException("Rol no encontrado: " + idRol));
        if (!AreaPorRol.puedeIniciarSesion(rol.getNombre())) {
            throw new ReglaDeNegocioException("El rol " + rol.getNombre()
                    + " no se puede asignar: los clientes no inician sesión");
        }
        return rol;
    }

    private static String area(Rol rol) {
        return AreaPorRol.deNombreRolBd(rol.getNombre()).orElseThrow();
    }

    private void cambiarHabilitado(Usuario usuario, boolean habilitado) {
        usuario.setHabilitado(habilitado);
        usuarioRepository.save(usuario);
        empleadoRepository.findByUsuario_IdUsuario(usuario.getIdUsuario()).ifPresent(e -> {
            e.setHabilitado(habilitado);
            empleadoRepository.save(e);
        });
    }

    // ------------------------------------------------------------------ utilidades

    private Usuario obtener(Integer idUsuario) {
        return usuarioRepository.findById(idUsuario)
                .orElseThrow(() -> new RecursoNoEncontradoException("Usuario no encontrado: " + idUsuario));
    }

    private void registrar(Integer idAdmin, Usuario afectado, String mensaje, Map<String, Object> extra) {
        Map<String, Object> detalle = new LinkedHashMap<>();
        detalle.put("correo", afectado.getEmail());
        detalle.putAll(extra);
        bitacoraService.registrarSeguridad(idAdmin, afectado.getIdUsuario(), mensaje, detalle);
    }

    private Fila fila(Usuario usuario) {
        return fila(usuario, empleadoRepository.findByUsuario_IdUsuario(usuario.getIdUsuario()),
                OffsetDateTime.now(clock));
    }

    private static Fila fila(Usuario u, Optional<Empleado> empleado, OffsetDateTime ahora) {
        boolean habilitada = Boolean.TRUE.equals(u.getHabilitado())
                && empleado.map(e -> Boolean.TRUE.equals(e.getHabilitado())).orElse(true);
        boolean bloqueada = u.getBloqueadoHasta() != null && u.getBloqueadoHasta().isAfter(ahora);
        EstadoCuenta estado = !habilitada ? EstadoCuenta.DESHABILITADO
                : bloqueada ? EstadoCuenta.BLOQUEADO : EstadoCuenta.ACTIVO;
        return new Fila(u.getIdUsuario(), u.getEmail(), u.getNombre(),
                u.getRol().getIdRol(), u.getRol().getNombre(),
                empleado.map(Empleado::getAreaResponsable).orElse(null),
                estado, estado == EstadoCuenta.BLOQUEADO ? u.getBloqueadoHasta() : null, u.getUltimoAcceso(),
                Boolean.TRUE.equals(u.getMfaActivo()));
    }

    /** username ya no sirve para entrar, pero la columna es obligatoria y unica: se arma con el correo. */
    private String usernameLibre(String correo) {
        String base = correo.substring(0, Math.max(correo.indexOf('@'), 0)).replaceAll("[^a-z0-9._-]", "");
        if (base.length() < 3) {
            base = "usuario";
        }
        base = base.length() > 24 ? base.substring(0, 24) : base;
        String candidato = base;
        for (int n = 2; usuarioRepository.existeUsername(candidato); n++) {
            candidato = base + "_" + n;
        }
        return Objects.requireNonNull(candidato);
    }

    private static String alAzar() {
        byte[] bytes = new byte[32];
        AZAR.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
