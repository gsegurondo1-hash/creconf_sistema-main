package com.creconf.frontend.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * V29: limite de intentos de inicio de sesion por direccion IP (por defecto 30 cada 15 minutos, de
 * cualquier cuenta). El bloqueo por cuenta (5 intentos) no frena a quien prueba UNA contraseña comun en
 * MUCHAS cuentas; esto si. Pasado el limite, vuelve a /login?error=demasiados sin revisar la clave.
 * Con un proxy delante (Render), la IP real llega por X-Forwarded-For (server.forward-headers-strategy).
 * Vive en memoria: con varias instancias de la app, cada una cuenta lo suyo (para eso, el limite del
 * proxy o de Cloudflare).
 */
public class LimiteDeIntentosPorIp extends OncePerRequestFilter {

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(LimiteDeIntentosPorIp.class);

    static final Duration VENTANA = Duration.ofMinutes(15);
    /** Tope de direcciones recordadas (memoria acotada aunque llegue un ataque desde muchas IP). */
    static final int MAX_IPS = 20_000;

    private final int maxIntentos;
    private final Clock reloj;
    private final Map<String, Deque<Long>> intentos = new ConcurrentHashMap<>();

    public LimiteDeIntentosPorIp(int maxIntentos, Clock reloj) {
        this.maxIntentos = maxIntentos;
        this.reloj = reloj;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !("POST".equals(request.getMethod()) && "/login".equals(request.getServletPath()));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain cadena)
            throws ServletException, IOException {
        if (!permitir(request.getRemoteAddr())) {
            log.warn("Demasiados intentos de inicio de sesion desde {}", request.getRemoteAddr());
            response.sendRedirect(request.getContextPath() + "/login?error=" + ManejadorFalloLogin.DEMASIADOS);
            return;
        }
        cadena.doFilter(request, response);
    }

    /** Registra el intento; false si esa IP ya paso el limite en la ventana. */
    boolean permitir(String ip) {
        long ahora = reloj.millis();
        long desde = ahora - VENTANA.toMillis();
        if (intentos.size() > MAX_IPS) {
            intentos.entrySet().removeIf(e -> {
                synchronized (e.getValue()) {
                    return e.getValue().isEmpty() || e.getValue().peekLast() < desde;
                }
            });
        }
        Deque<Long> deIp = intentos.computeIfAbsent(ip == null ? "?" : ip, k -> new ArrayDeque<>());
        synchronized (deIp) {
            while (!deIp.isEmpty() && deIp.peekFirst() < desde) {
                deIp.pollFirst();
            }
            if (deIp.size() >= maxIntentos) {
                return false;
            }
            deIp.addLast(ahora);
            return true;
        }
    }
}
