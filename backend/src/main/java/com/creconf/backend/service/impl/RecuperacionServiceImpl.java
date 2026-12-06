package com.creconf.backend.service.impl;

import com.creconf.backend.dto.Usuarios;
import com.creconf.backend.entity.Empleado;
import com.creconf.backend.entity.TokenRestablecimiento;
import com.creconf.backend.entity.Usuario;
import com.creconf.backend.exception.RecursoNoEncontradoException;
import com.creconf.backend.exception.ReglaDeNegocioException;
import com.creconf.backend.repository.EmpleadoRepository;
import com.creconf.backend.repository.TokenRestablecimientoRepository;
import com.creconf.backend.repository.UsuarioRepository;
import com.creconf.backend.seguridad.AreaPorRol;
import com.creconf.backend.seguridad.PoliticaContrasena;
import com.creconf.backend.seguridad.SeguridadProperties;
import com.creconf.backend.service.BitacoraService;
import com.creconf.backend.service.CorreoService;
import com.creconf.backend.service.RecuperacionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.mail.MailException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Map;
import java.util.Optional;

@Service
@Validated
@RequiredArgsConstructor
@Transactional
@Slf4j
public class RecuperacionServiceImpl implements RecuperacionService {

    /** 32 bytes al azar = 256 bits; en el enlace viajan como 43 caracteres. */
    private static final int BYTES_TOKEN = 32;
    private static final SecureRandom AZAR = new SecureRandom();

    private final UsuarioRepository usuarioRepository;
    private final EmpleadoRepository empleadoRepository;
    private final TokenRestablecimientoRepository tokenRepository;
    private final CorreoService correoService;
    private final BitacoraService bitacoraService;
    private final PasswordEncoder passwordEncoder;
    private final SeguridadProperties propiedades;
    private final Clock clock;
    /** V29: avisa a la aplicacion web que cierre las sesiones de la cuenta cambiada. */
    private final org.springframework.context.ApplicationEventPublisher eventos;

    @Override
    public void solicitar(String correo) {
        Optional<Usuario> encontrado = usuarioRepository.buscarPorCorreo(Usuarios.normalizarCorreo(correo))
                .filter(this::puedeEntrar);
        if (encontrado.isEmpty()) {
            return; // misma respuesta que si existiera
        }
        Usuario usuario = encontrado.get();
        OffsetDateTime ahora = OffsetDateTime.now(clock);

        long recientes = tokenRepository.contarDesde(usuario.getIdUsuario(),
                TokenRestablecimiento.RECUPERACION, ahora.minusHours(1));
        if (recientes >= propiedades.getMaxSolicitudesPorHora()) {
            bitacoraService.registrarSeguridad(null, usuario.getIdUsuario(),
                    "Solicitud de recuperación de contraseña rechazada (máximo "
                            + propiedades.getMaxSolicitudesPorHora() + " por hora)",
                    Map.of("correo", usuario.getEmail()));
            return;
        }

        String token = crearToken(usuario, TokenRestablecimiento.RECUPERACION,
                ahora, ahora.plusMinutes(propiedades.getMinutosValidezEnlace()));
        bitacoraService.registrarSeguridad(null, usuario.getIdUsuario(),
                "Solicitud de recuperación de contraseña", Map.of("correo", usuario.getEmail()));
        try {
            enviarEnlaceDeRecuperacion(usuario, token);
        } catch (MailException | IllegalStateException e) {
            // No se le dice a quien pregunta (revelaria que el correo existe); queda en el log, sin el token.
            log.error("No se pudo enviar el correo de recuperación a {}: {}", usuario.getEmail(), e.getMessage());
        }
    }

    @Override
    @Transactional(readOnly = true)
    public boolean enlaceVigente(String token) {
        return buscarVigente(token).isPresent();
    }

    @Override
    public void restablecer(String token, String contrasenaNueva) {
        TokenRestablecimiento vigente = buscarVigente(token)
                .orElseThrow(() -> new ReglaDeNegocioException(ENLACE_NO_SIRVE));
        PoliticaContrasena.exigir(contrasenaNueva);

        OffsetDateTime ahora = OffsetDateTime.now(clock);
        Usuario usuario = vigente.getUsuario();
        eventos.publishEvent(new com.creconf.backend.seguridad.CuentaCambiada(usuario.getIdUsuario(), "contraseña restablecida con el enlace del correo"));
        usuario.setPassword(passwordEncoder.encode(contrasenaNueva));
        usuario.setIntentosFallidos(0);
        usuario.setBloqueadoHasta(null);
        usuarioRepository.save(usuario);

        // Un solo uso: este y cualquier otro enlace pendiente del usuario dejan de servir.
        tokenRepository.findByUsuario_IdUsuarioAndFechaUsoIsNull(usuario.getIdUsuario())
                .forEach(t -> t.setFechaUso(ahora));

        bitacoraService.registrarSeguridad(usuario.getIdUsuario(), usuario.getIdUsuario(),
                TokenRestablecimiento.INVITACION.equals(vigente.getTipo())
                        ? "Contraseña creada con el enlace de invitación"
                        : "Contraseña restablecida con el enlace del correo",
                Map.of("correo", usuario.getEmail()));
    }

    @Override
    public void enviarInvitacion(Integer idUsuario) {
        Usuario usuario = usuarioRepository.findById(idUsuario)
                .orElseThrow(() -> new RecursoNoEncontradoException("Usuario no encontrado: " + idUsuario));
        OffsetDateTime ahora = OffsetDateTime.now(clock);
        tokenRepository.findByUsuario_IdUsuarioAndFechaUsoIsNull(idUsuario).forEach(t -> t.setFechaUso(ahora));

        String token = crearToken(usuario, TokenRestablecimiento.INVITACION,
                ahora, ahora.plusHours(propiedades.getHorasValidezInvitacion()));
        try {
            enviarEnlaceDeInvitacion(usuario, token);
        } catch (MailException | IllegalStateException e) {
            log.error("No se pudo enviar la invitación a {}: {}", usuario.getEmail(), e.getMessage());
            throw new ReglaDeNegocioException("No se pudo enviar el correo a " + usuario.getEmail()
                    + ". Inténtalo de nuevo en unos minutos; si sigue fallando, revisa el servicio de correo.");
        }
    }

    // ------------------------------------------------------------------ tokens

    /** Crea el token, guarda SOLO su hash y devuelve el token para ponerlo en el enlace. */
    private String crearToken(Usuario usuario, String tipo, OffsetDateTime ahora, OffsetDateTime vence) {
        byte[] bytes = new byte[BYTES_TOKEN];
        AZAR.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        tokenRepository.save(TokenRestablecimiento.builder()
                .usuario(usuario)
                .tokenHash(hash(token))
                .tipo(tipo)
                .fechaCreacion(ahora)
                .fechaVencimiento(vence)
                .build());
        return token;
    }

    private Optional<TokenRestablecimiento> buscarVigente(String token) {
        if (token == null || token.isBlank() || token.length() > 200) {
            return Optional.empty();
        }
        OffsetDateTime ahora = OffsetDateTime.now(clock);
        return tokenRepository.buscarPorHash(hash(token.trim())).filter(t -> t.sirve(ahora));
    }

    static String hash(String token) {
        try {
            byte[] sha = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(sha);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 no disponible", e);
        }
    }

    /** Misma regla que el login: rol de empleado, y usuario y empleado habilitados. */
    private boolean puedeEntrar(Usuario usuario) {
        return AreaPorRol.puedeIniciarSesion(usuario.getRol().getNombre())
                && Boolean.TRUE.equals(usuario.getHabilitado())
                && empleadoRepository.findByUsuario_IdUsuario(usuario.getIdUsuario())
                        .map(Empleado::getHabilitado).map(Boolean.TRUE::equals).orElse(true);
    }

    // ------------------------------------------------------------------ correos

    private String enlace(String token) {
        String base = propiedades.getUrlBase().replaceAll("/+$", "");
        return base + "/restablecer-contrasena?token=" + token;
    }

    private void enviarEnlaceDeRecuperacion(Usuario usuario, String token) {
        String enlace = enlace(token);
        int minutos = propiedades.getMinutosValidezEnlace();
        String texto = """
                Hola %s:

                Recibimos una solicitud para restablecer tu contraseña de CRECONF.
                Abre este enlace para elegir una contraseña nueva:

                %s

                El enlace vale %d minutos y se puede usar una sola vez.
                Si no fuiste tú, ignora este correo: tu contraseña no cambia.
                """.formatted(usuario.getNombre(), enlace, minutos);
        String html = """
                <p>Hola %s:</p>
                <p>Recibimos una solicitud para restablecer tu contraseña de <b>CRECONF</b>.</p>
                <p><a href="%s">Elegir una contraseña nueva</a></p>
                <p>El enlace vale %d minutos y se puede usar una sola vez.<br>
                Si no fuiste tú, ignora este correo: tu contraseña no cambia.</p>
                """.formatted(escapar(usuario.getNombre()), enlace, minutos);
        correoService.enviar(usuario.getEmail(), "CRECONF: restablecer tu contraseña", texto, html);
    }

    private void enviarEnlaceDeInvitacion(Usuario usuario, String token) {
        String enlace = enlace(token);
        int horas = propiedades.getHorasValidezInvitacion();
        String texto = """
                Hola %s:

                El administrador de CRECONF te envió este enlace para crear tu contraseña.
                Tu correo para iniciar sesión es %s y tu rol es %s.

                %s

                El enlace vale %d horas y se puede usar una sola vez.
                Si vence, pide otro en la pantalla de inicio de sesión («¿Olvidaste tu contraseña?»).
                """.formatted(usuario.getNombre(), usuario.getEmail(), usuario.getRol().getNombre(), enlace, horas);
        String html = """
                <p>Hola %s:</p>
                <p>El administrador de <b>CRECONF</b> te envió este enlace para crear tu contraseña.<br>
                Tu correo para iniciar sesión es <b>%s</b> y tu rol es <b>%s</b>.</p>
                <p><a href="%s">Crear mi contraseña</a></p>
                <p>El enlace vale %d horas y se puede usar una sola vez.<br>
                Si vence, pide otro en la pantalla de inicio de sesión («¿Olvidaste tu contraseña?»).</p>
                """.formatted(escapar(usuario.getNombre()), escapar(usuario.getEmail()),
                escapar(usuario.getRol().getNombre()), enlace, horas);
        correoService.enviar(usuario.getEmail(), "CRECONF: crea tu contraseña", texto, html);
    }

    private static String escapar(String texto) {
        return texto == null ? "" : texto.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
