package com.creconf.backend.service.impl;

import com.creconf.backend.dto.Mfa;
import com.creconf.backend.entity.Usuario;
import com.creconf.backend.exception.RecursoNoEncontradoException;
import com.creconf.backend.exception.ReglaDeNegocioException;
import com.creconf.backend.repository.UsuarioRepository;
import com.creconf.backend.seguridad.CifradoSecretos;
import com.creconf.backend.seguridad.Roles;
import com.creconf.backend.seguridad.Totp;
import com.creconf.backend.service.AccesoService;
import com.creconf.backend.service.BitacoraService;
import com.creconf.backend.service.MfaService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Map;

@Service
@Validated
@RequiredArgsConstructor
@Transactional
public class MfaServiceImpl implements MfaService {

    static final String EMISOR = "CRECONF";
    private static final SecureRandom AZAR = new SecureRandom();

    private final UsuarioRepository usuarioRepository;
    private final CifradoSecretos cifrado;
    private final AccesoService accesoService;
    private final BitacoraService bitacoraService;
    private final Clock clock;
    /** V29: avisa a la aplicacion web que cierre las sesiones de la cuenta cambiada. */
    private final org.springframework.context.ApplicationEventPublisher eventos;

    @Override
    public boolean disponible() {
        return cifrado.disponible();
    }

    @Override
    @Transactional(readOnly = true)
    public boolean activa(Integer idUsuario) {
        return usuarioRepository.findById(idUsuario).map(u -> Boolean.TRUE.equals(u.getMfaActivo())).orElse(false);
    }

    @Override
    public Mfa.Activacion iniciarActivacion(Integer idUsuario) {
        exigirDisponible();
        Usuario u = obtener(idUsuario);
        if (Boolean.TRUE.equals(u.getMfaActivo())) {
            throw new ReglaDeNegocioException("La verificación en dos pasos ya está activa");
        }
        String secreto = Totp.nuevoSecreto(AZAR);
        u.setMfaSecreto(cifrado.cifrar(secreto));
        u.setMfaUltimoPaso(null);
        usuarioRepository.saveAndFlush(u);
        return new Mfa.Activacion(enGrupos(secreto), Totp.uri(EMISOR, u.getEmail(), secreto));
    }

    @Override
    public void activar(Integer idUsuario, String codigo) {
        exigirDisponible();
        Usuario u = obtener(idUsuario);
        if (Boolean.TRUE.equals(u.getMfaActivo())) {
            throw new ReglaDeNegocioException("La verificación en dos pasos ya está activa");
        }
        if (u.getMfaSecreto() == null) {
            throw new ReglaDeNegocioException("Primero pulsa «Activar» para ver el código QR");
        }
        long paso = comprobar(u, codigo);
        if (paso < 0) {
            throw new ReglaDeNegocioException("El código no es correcto. Escribe el que muestra ahora la app "
                    + "(cambia cada 30 segundos) y revisa que la hora del celular sea automática.");
        }
        u.setMfaActivo(true);
        u.setMfaUltimoPaso(paso);
        usuarioRepository.saveAndFlush(u);
        bitacoraService.registrarSeguridad(idUsuario, idUsuario, "Activó la verificación en dos pasos",
                Map.of("correo", u.getEmail()));
    }

    @Override
    public void desactivar(Integer idUsuario, String codigo) {
        Usuario u = obtener(idUsuario);
        if (!Boolean.TRUE.equals(u.getMfaActivo())) {
            throw new ReglaDeNegocioException("La verificación en dos pasos no está activa");
        }
        if (comprobar(u, codigo) < 0) {
            throw new ReglaDeNegocioException("El código no es correcto: para desactivarla escribe el código actual de la app");
        }
        apagar(u);
        bitacoraService.registrarSeguridad(idUsuario, idUsuario, "Desactivó la verificación en dos pasos",
                Map.of("correo", u.getEmail()));
    }

    @Override
    public void quitar(Integer idAdmin, Integer idUsuario) {
        Usuario admin = obtener(idAdmin);
        if (!Roles.ADMINISTRADOR.equals(Roles.desdeNombreBd(admin.getRol().getNombre()))
                || !Boolean.TRUE.equals(admin.getHabilitado())) {
            throw new ReglaDeNegocioException("Solo un Administrador puede quitar la verificación en dos pasos");
        }
        if (idAdmin.equals(idUsuario)) {
            throw new ReglaDeNegocioException("La tuya la desactivas desde Mi cuenta, con un código de la app");
        }
        Usuario u = obtener(idUsuario);
        if (!Boolean.TRUE.equals(u.getMfaActivo())) {
            throw new ReglaDeNegocioException(u.getEmail() + " no tiene la verificación en dos pasos activa");
        }
        apagar(u);
        eventos.publishEvent(new com.creconf.backend.seguridad.CuentaCambiada(idUsuario, "verificación en dos pasos quitada"));
        bitacoraService.registrarSeguridad(idAdmin, idUsuario,
                "El Administrador quitó la verificación en dos pasos (por ejemplo, perdió el celular)",
                Map.of("correo", u.getEmail()));
    }

    @Override
    public boolean verificarAlEntrar(Integer idUsuario, String codigo) {
        Usuario u = obtener(idUsuario);
        if (!Boolean.TRUE.equals(u.getMfaActivo())) {
            return true;
        }
        OffsetDateTime ahora = OffsetDateTime.now(clock);
        if (u.getBloqueadoHasta() != null && u.getBloqueadoHasta().isAfter(ahora)) {
            return false;
        }
        long paso = comprobar(u, codigo);
        if (paso < 0) {
            accesoService.registrarLoginFallido(u.getEmail()); // cuenta para el bloqueo por intentos
            return false;
        }
        u.setMfaUltimoPaso(paso);
        usuarioRepository.saveAndFlush(u);
        return true;
    }

    // ------------------------------------------------------------------

    private long comprobar(Usuario u, String codigo) {
        String secreto = cifrado.descifrar(u.getMfaSecreto());
        long ultimo = u.getMfaUltimoPaso() == null ? -1 : u.getMfaUltimoPaso();
        return Totp.verificar(secreto, codigo, Instant.now(clock), ultimo);
    }

    private void apagar(Usuario u) {
        u.setMfaActivo(false);
        u.setMfaSecreto(null);
        u.setMfaUltimoPaso(null);
        usuarioRepository.saveAndFlush(u);
    }

    private void exigirDisponible() {
        if (!cifrado.disponible()) {
            throw new ReglaDeNegocioException("La verificación en dos pasos no está disponible en este servidor "
                    + "(falta configurar MFA_CLAVE). Avísale al Administrador.");
        }
    }

    private Usuario obtener(Integer idUsuario) {
        return usuarioRepository.findById(idUsuario)
                .orElseThrow(() -> new RecursoNoEncontradoException("Usuario no encontrado: " + idUsuario));
    }

    /** "ABCDEFGH..." -> "ABCD EFGH ..." (mas facil de copiar a mano). */
    static String enGrupos(String secreto) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < secreto.length(); i++) {
            if (i > 0 && i % 4 == 0) {
                sb.append(' ');
            }
            sb.append(secreto.charAt(i));
        }
        return sb.toString();
    }
}
