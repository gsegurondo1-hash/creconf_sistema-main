package com.creconf.backend.service.impl;

import com.creconf.backend.dto.Usuarios;
import com.creconf.backend.entity.Usuario;
import com.creconf.backend.repository.UsuarioRepository;
import com.creconf.backend.seguridad.AreaPorRol;
import com.creconf.backend.seguridad.SeguridadProperties;
import com.creconf.backend.service.AccesoService;
import com.creconf.backend.service.BitacoraService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Transactional
public class AccesoServiceImpl implements AccesoService {

    private final UsuarioRepository usuarioRepository;
    private final BitacoraService bitacoraService;
    private final SeguridadProperties propiedades;
    private final Clock clock;

    @Override
    public void registrarLoginFallido(String correo) {
        Optional<Usuario> encontrado = buscar(correo);
        if (encontrado.isEmpty()) {
            // No se cuenta nada (no hay cuenta), pero queda el intento.
            bitacoraService.registrarSeguridad(null, null, "Inicio de sesión fallido (correo no registrado)",
                    Map.of("correo", recortar(Usuarios.normalizarCorreo(correo))));
            return;
        }
        Usuario usuario = encontrado.get();
        OffsetDateTime ahora = OffsetDateTime.now(clock);
        liberarSiElBloqueoVencio(usuario, ahora);

        int intentos = usuario.getIntentosFallidos() + 1;
        usuario.setIntentosFallidos(intentos);
        bitacoraService.registrarSeguridad(null, usuario.getIdUsuario(),
                "Inicio de sesión fallido (intento " + intentos + " de " + propiedades.getMaxIntentos() + ")",
                Map.of("correo", usuario.getEmail()));

        if (intentos >= propiedades.getMaxIntentos()) {
            usuario.setBloqueadoHasta(ahora.plusMinutes(propiedades.getMinutosBloqueo()));
            bitacoraService.registrarSeguridad(null, usuario.getIdUsuario(),
                    "Cuenta bloqueada por " + propiedades.getMinutosBloqueo() + " minutos tras "
                            + intentos + " intentos fallidos",
                    Map.of("correo", usuario.getEmail(), "bloqueado_hasta", usuario.getBloqueadoHasta().toString()));
        }
        usuarioRepository.save(usuario);
    }

    @Override
    public void registrarLoginCorrecto(Integer idUsuario) {
        usuarioRepository.findById(idUsuario).ifPresent(usuario -> {
            OffsetDateTime ahora = OffsetDateTime.now(clock);
            liberarSiElBloqueoVencio(usuario, ahora);
            usuario.setIntentosFallidos(0);
            usuario.setUltimoAcceso(ahora);
            usuarioRepository.save(usuario);
            bitacoraService.registrarSeguridad(idUsuario, idUsuario, "Inicio de sesión correcto",
                    Map.of("correo", usuario.getEmail()));
        });
    }

    @Override
    @Transactional(readOnly = true)
    public long minutosDeBloqueoRestantes(String correo) {
        OffsetDateTime ahora = OffsetDateTime.now(clock);
        return buscar(correo)
                .map(Usuario::getBloqueadoHasta)
                .filter(hasta -> hasta.isAfter(ahora))
                .map(hasta -> Math.max(1, (Duration.between(ahora, hasta).toSeconds() + 59) / 60))
                .orElse(0L);
    }

    /** El bloqueo vence solo: al primer intento despues del plazo se limpia y el contador vuelve a 0. */
    private void liberarSiElBloqueoVencio(Usuario usuario, OffsetDateTime ahora) {
        if (usuario.getBloqueadoHasta() != null && !usuario.getBloqueadoHasta().isAfter(ahora)) {
            usuario.setBloqueadoHasta(null);
            usuario.setIntentosFallidos(0);
            bitacoraService.registrarSeguridad(null, usuario.getIdUsuario(),
                    "Cuenta desbloqueada (venció el bloqueo)", Map.of("correo", usuario.getEmail()));
        }
    }

    /** Solo cuentas que pueden iniciar sesion (los clientes no). */
    private Optional<Usuario> buscar(String correo) {
        String buscado = Usuarios.normalizarCorreo(correo);
        if (buscado == null || buscado.isEmpty()) {
            return Optional.empty();
        }
        return usuarioRepository.buscarPorCorreo(buscado)
                .filter(u -> AreaPorRol.puedeIniciarSesion(u.getRol().getNombre()));
    }

    private static String recortar(String texto) {
        return texto == null ? "" : texto.length() <= 100 ? texto : texto.substring(0, 100);
    }
}
