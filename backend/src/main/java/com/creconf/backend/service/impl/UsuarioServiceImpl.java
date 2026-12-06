package com.creconf.backend.service.impl;

import com.creconf.backend.dto.UsuarioResponse;
import com.creconf.backend.dto.Usuarios;
import com.creconf.backend.entity.Rol;
import com.creconf.backend.entity.TemaVisual;
import com.creconf.backend.entity.Usuario;
import com.creconf.backend.exception.DuplicadoException;
import com.creconf.backend.exception.RecursoNoEncontradoException;
import com.creconf.backend.exception.ReglaDeNegocioException;
import com.creconf.backend.repository.RolRepository;
import com.creconf.backend.repository.TokenRestablecimientoRepository;
import com.creconf.backend.repository.UsuarioRepository;
import com.creconf.backend.seguridad.PoliticaContrasena;
import com.creconf.backend.service.BitacoraService;
import com.creconf.backend.service.UsuarioService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class UsuarioServiceImpl implements UsuarioService {

    private final UsuarioRepository usuarioRepository;
    private final RolRepository rolRepository;
    private final PasswordEncoder passwordEncoder;
    private final TokenRestablecimientoRepository tokenRepository;
    private final BitacoraService bitacoraService;
    private final Clock clock;
    /** V29: avisa a la aplicacion web que cierre las sesiones de la cuenta cambiada. */
    private final org.springframework.context.ApplicationEventPublisher eventos;

    @Override
    public Usuario crear(Integer idRol, String username, String nombre, String telefono, String email,
                          String passwordPlano, String direccion) {
        String usuarioNormalizado = Usuarios.normalizar(username);
        if (usuarioNormalizado == null || usuarioNormalizado.isEmpty()) {
            throw new ReglaDeNegocioException("El usuario es obligatorio");
        }
        if (!usuarioNormalizado.matches(Usuarios.PATRON_USERNAME)) {
            throw new ReglaDeNegocioException(Usuarios.MENSAJE_USERNAME);
        }
        if (usuarioRepository.existeUsername(usuarioNormalizado)) {
            throw new DuplicadoException("Ya existe el usuario '" + usuarioNormalizado + "'");
        }
        String correo = Usuarios.normalizarCorreo(email);
        if (usuarioRepository.existeCorreo(correo)) {
            throw new DuplicadoException("Ya existe un usuario registrado con el correo " + correo);
        }
        Rol rol = rolRepository.findById(idRol)
                .orElseThrow(() -> new RecursoNoEncontradoException("Rol no encontrado: " + idRol));

        Usuario usuario = Usuario.builder()
                .rol(rol)
                .username(usuarioNormalizado)
                .nombre(nombre)
                .telefono(telefono)
                .email(correo)
                .password(passwordEncoder.encode(passwordPlano))
                .direccion(direccion)
                .habilitado(true)
                .build();

        return usuarioRepository.save(usuario);
    }

    @Override
    @Transactional(readOnly = true)
    public UsuarioResponse buscarPorId(Integer idUsuario) {
        return toResponse(obtener(idUsuario));
    }

    @Override
    @Transactional(readOnly = true)
    public Usuario buscarEntidadPorEmail(String email) {
        return usuarioRepository.buscarPorCorreo(Usuarios.normalizarCorreo(email))
                .orElseThrow(() -> new RecursoNoEncontradoException("Usuario no encontrado: " + email));
    }

    @Override
    @Transactional(readOnly = true)
    public Usuario buscarEntidadPorUsername(String username) {
        return usuarioRepository.buscarPorUsername(Usuarios.normalizar(username))
                .orElseThrow(() -> new RecursoNoEncontradoException("Usuario no encontrado: " + username));
    }

    @Override
    public void cambiarPassword(Integer idUsuario, String passwordActual, String passwordNuevo) {
        eventos.publishEvent(new com.creconf.backend.seguridad.CuentaCambiada(idUsuario, "contraseña cambiada"));
        Usuario usuario = obtener(idUsuario);
        if (!passwordEncoder.matches(passwordActual, usuario.getPassword())) {
            throw new ReglaDeNegocioException("La contraseña actual no es correcta");
        }
        PoliticaContrasena.exigir(passwordNuevo);
        usuario.setPassword(passwordEncoder.encode(passwordNuevo));
        usuarioRepository.save(usuario);
        invalidarEnlaces(idUsuario);
        bitacoraService.registrarSeguridad(idUsuario, idUsuario, "Contraseña cambiada por el propio usuario",
                Map.of("correo", usuario.getEmail()));
    }

    /** Al cambiar la contraseña, los enlaces de recuperacion pendientes dejan de servir. */
    private void invalidarEnlaces(Integer idUsuario) {
        OffsetDateTime ahora = OffsetDateTime.now(clock);
        tokenRepository.findByUsuario_IdUsuarioAndFechaUsoIsNull(idUsuario).forEach(t -> t.setFechaUso(ahora));
    }

    @Override
    @Transactional(readOnly = true)
    public List<UsuarioResponse> listar() {
        return usuarioRepository.findAll(Sort.by("idUsuario")).stream().map(this::toResponse).toList();
    }

    @Override
    public void restablecerPassword(Integer idUsuario, String passwordNuevo) {
        eventos.publishEvent(new com.creconf.backend.seguridad.CuentaCambiada(idUsuario, "contraseña restablecida por el Administrador"));
        PoliticaContrasena.exigir(passwordNuevo);
        Usuario usuario = obtener(idUsuario);
        usuario.setPassword(passwordEncoder.encode(passwordNuevo));
        usuarioRepository.save(usuario);
        invalidarEnlaces(idUsuario);
    }

    @Override
    public UsuarioResponse actualizarPerfil(Integer idUsuario, String nombre, String telefono, String direccion) {
        if (nombre == null || nombre.isBlank()) {
            throw new ReglaDeNegocioException("El nombre es obligatorio");
        }
        Usuario usuario = obtener(idUsuario);
        usuario.setNombre(nombre.trim());
        usuario.setTelefono(telefono == null || telefono.isBlank() ? null : telefono.trim());
        usuario.setDireccion(direccion == null || direccion.isBlank() ? null : direccion.trim());
        return toResponse(usuarioRepository.save(usuario));
    }

    @Override
    public void habilitar(Integer idUsuario) {
        Usuario usuario = obtener(idUsuario);
        usuario.setHabilitado(true);
        usuarioRepository.save(usuario);
    }

    @Override
    public void deshabilitar(Integer idUsuario) {
        eventos.publishEvent(new com.creconf.backend.seguridad.CuentaCambiada(idUsuario, "cuenta deshabilitada"));
        Usuario usuario = obtener(idUsuario);
        usuario.setHabilitado(false);
        usuarioRepository.save(usuario);
    }

    @Override
    @Transactional(readOnly = true)
    public TemaVisual temaPreferido(Integer idUsuario) {
        return obtener(idUsuario).getTemaPreferido();
    }

    @Override
    public void cambiarTema(Integer idUsuario, TemaVisual tema) {
        if (tema == null) {
            throw new ReglaDeNegocioException("Elige el tema claro u oscuro");
        }
        Usuario usuario = obtener(idUsuario);
        usuario.setTemaPreferido(tema);
        usuarioRepository.save(usuario);
    }

    private Usuario obtener(Integer idUsuario) {
        return usuarioRepository.findById(idUsuario)
                .orElseThrow(() -> new RecursoNoEncontradoException("Usuario no encontrado: " + idUsuario));
    }

    private UsuarioResponse toResponse(Usuario u) {
        return new UsuarioResponse(
                u.getIdUsuario(), u.getRol().getIdRol(), u.getRol().getNombre(),
                u.getUsername(), u.getNombre(), u.getTelefono(), u.getEmail(), u.getDireccion(),
                u.getFechaRegistro(), u.getHabilitado()
        );
    }
}
