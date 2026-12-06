package com.creconf.backend.seguridad;

import com.creconf.backend.service.AccesoService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.security.authentication.event.AuthenticationFailureBadCredentialsEvent;
import org.springframework.security.authentication.event.AuthenticationSuccessEvent;
import org.springframework.stereotype.Component;

/**
 * Escucha los eventos de Spring Security: cada login fallido suma un
 * intento (y puede bloquear la cuenta) y cada login correcto pone el
 * contador en 0. Del evento solo se usa el correo: la contraseña nunca
 * se lee ni se registra.
 */
@Component
@RequiredArgsConstructor
public class EventosDeLogin {

    private final AccesoService accesoService;

    @EventListener
    public void alFallar(AuthenticationFailureBadCredentialsEvent evento) {
        accesoService.registrarLoginFallido(evento.getAuthentication().getName());
    }

    @EventListener
    public void alEntrar(AuthenticationSuccessEvent evento) {
        if (evento.getAuthentication().getPrincipal() instanceof CuentaCreconf cuenta) {
            accesoService.registrarLoginCorrecto(cuenta.getIdUsuario());
        }
    }
}
