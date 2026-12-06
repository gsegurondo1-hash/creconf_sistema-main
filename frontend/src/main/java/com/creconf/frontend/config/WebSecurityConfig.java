package com.creconf.frontend.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.header.writers.DelegatingRequestMatcherHeaderWriter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;
import org.springframework.security.web.header.writers.StaticHeadersWriter;
import org.springframework.security.web.header.writers.frameoptions.XFrameOptionsHeaderWriter;
import org.springframework.security.web.header.writers.frameoptions.XFrameOptionsHeaderWriter.XFrameOptionsMode;
import org.springframework.security.web.util.matcher.AntPathRequestMatcher;
import org.springframework.security.web.util.matcher.NegatedRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import com.vaadin.flow.spring.security.VaadinWebSecurity;
import com.creconf.frontend.views.LoginView;

/**
 * Seguridad HTTP de la aplicacion web (Vaadin).
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity(jsr250Enabled = true)
public class WebSecurityConfig extends VaadinWebSecurity {

    /** La unica ruta de Actuator publicada (ver application.properties). */
    static final String RUTA_SALUD = "/actuator/health";

    /** Imagenes de marca, publicas: sin ellas el inicio de sesion no muestra el logo. */
    static final String RUTA_IMAGENES = "/images/**";

    /**
     * Paginas "sin conexion" de la app instalada (PWA). Sin internet, Vaadin muestra
     * offline-stub.html (su copia de offline.html) dentro de un iframe de la propia app:
     * necesitan X-Frame-Options SAMEORIGIN en vez de DENY.
     */
    static final RequestMatcher PAGINAS_SIN_CONEXION = new OrRequestMatcher(
            new AntPathRequestMatcher("/offline.html"), new AntPathRequestMatcher("/offline-stub.html"));

    /**
     * Content-Security-Policy. Vaadin Flow necesita 'unsafe-inline' y 'unsafe-eval' en los scripts
     * (asi arranca su cliente) y estilos en linea; todo lo demas queda cerrado a la propia app:
     * nada de scripts, imagenes, fuentes ni conexiones a otros dominios, ni plugins, ni formularios
     * hacia afuera. data: y blob: son para las vistas previas de imagenes y los PDF.
     */
    static final String POLITICA_DE_CONTENIDO = String.join("; ",
            "default-src 'self'",
            "script-src 'self' 'unsafe-inline' 'unsafe-eval'",
            "style-src 'self' 'unsafe-inline'",
            "img-src 'self' data: blob:",
            "font-src 'self' data:",
            "connect-src 'self'",
            "worker-src 'self'",
            "manifest-src 'self'",
            "frame-src 'self' blob:",
            "object-src 'none'",
            "base-uri 'self'",
            "form-action 'self'");

    private final ManejadorFalloLogin manejadorFalloLogin;

    /** V28: verificacion en dos pasos. */
    private final com.creconf.backend.service.MfaService mfa;

    /** V29: valores ajustables (MFA obligatoria para el Administrador, limite por IP). */
    private final com.creconf.backend.seguridad.SeguridadProperties propiedades;
    private final java.time.Clock reloj;

    /** V29: registro de sesiones abiertas (para cerrarlas al cambiar la cuenta, ver CierreDeSesiones). */
    private final org.springframework.security.core.session.SessionRegistry registroDeSesiones =
            new org.springframework.security.core.session.SessionRegistryImpl();

    @org.springframework.context.annotation.Bean
    public org.springframework.security.core.session.SessionRegistry registroDeSesiones() {
        return registroDeSesiones;
    }

    /** Avisa al registro cuando una sesion termina (sin esto el registro crece para siempre). */
    @org.springframework.context.annotation.Bean
    public static org.springframework.security.web.session.HttpSessionEventPublisher avisoDeSesiones() {
        return new org.springframework.security.web.session.HttpSessionEventPublisher();
    }

    /** Solo en desarrollo: destinos extra para connect-src (el LiveReload de devtools). Vacio en la nube. */
    private final String conexionesDeDesarrollo;

    public WebSecurityConfig(ManejadorFalloLogin manejadorFalloLogin,
                             @Value("${creconf.seguridad.csp-conexiones-desarrollo:}") String conexionesDeDesarrollo,
                             com.creconf.backend.service.MfaService mfa,
                             com.creconf.backend.seguridad.SeguridadProperties propiedades,
                             java.time.Clock reloj) {
        this.manejadorFalloLogin = manejadorFalloLogin;
        this.mfa = mfa;
        this.propiedades = propiedades;
        this.reloj = reloj;
        this.conexionesDeDesarrollo = conexionesDeDesarrollo == null ? "" : conexionesDeDesarrollo.trim();
    }

    @Override
    protected void configure(HttpSecurity http) throws Exception {
        // Health check publico (Render lo llama sin iniciar sesion). Va ANTES de super.configure,
        // que cierra todo lo demas.
        http.authorizeHttpRequests(rutas -> rutas
                .requestMatchers(new AntPathRequestMatcher(RUTA_SALUD)).permitAll()
                // logo e isotipo (META-INF/resources/images): los muestra la pantalla de inicio de sesion
                .requestMatchers(new AntPathRequestMatcher(RUTA_IMAGENES)).permitAll());
        super.configure(http);
        setLoginView(http, LoginView.class);
        // Al fallar, vuelve a /login indicando el motivo (bloqueada, deshabilitada o credenciales).
        http.formLogin(formulario -> formulario.failureHandler(manejadorFalloLogin));
        // V28: con la contraseña correcta, quien tiene la verificacion en dos pasos va a /verificar-codigo
        // (sin rol hasta escribir el codigo); el resto sigue como lo arma Vaadin (vuelve a donde iba).
        org.springframework.security.web.authentication.AuthenticationSuccessHandler normal =
                http.getSharedObject(com.vaadin.flow.spring.security.VaadinSavedRequestAwareAuthenticationSuccessHandler.class);
        if (normal == null) {
            normal = new org.springframework.security.web.authentication.SavedRequestAwareAuthenticationSuccessHandler();
        }
        ExitoDeLogin exito = new ExitoDeLogin(mfa, normal, propiedades.isMfaObligatoriaAdmin());
        http.formLogin(formulario -> formulario.successHandler(exito));
        // V29: cada sesion queda registrada; al cambiar el rol, deshabilitar o cambiar la contraseña de
        // una cuenta, sus sesiones se cierran al instante (CierreDeSesiones).
        http.sessionManagement(sesiones -> sesiones.maximumSessions(-1)
                .sessionRegistry(registroDeSesiones)
                .expiredSessionStrategy(CierreDeSesiones.alVencer()));
        // V29: tope de intentos de inicio de sesion por direccion IP
        http.addFilterBefore(new LimiteDeIntentosPorIp(propiedades.getMaxLoginsPorIp(), reloj),
                org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter.class);
        // Ninguna pagina se puede mostrar dentro de un iframe (DENY), salvo las de "sin conexion",
        // que solo la propia app puede mostrar (SAMEORIGIN).
        http.headers(cabeceras -> cabeceras
                // De donde puede cargar cosas la pagina: solo de la propia app. Aunque alguien lograra
                // meter un texto malicioso, el navegador no lo deja cargar ni enviar nada a otro sitio.
                .contentSecurityPolicy(csp -> csp.policyDirectives(conexionesDeDesarrollo.isEmpty() ? POLITICA_DE_CONTENIDO
                        : POLITICA_DE_CONTENIDO.replace("connect-src 'self'", "connect-src 'self' " + conexionesDeDesarrollo)))
                // Al salir a otro sitio no se manda la direccion completa (puede llevar el token de un enlace).
                .referrerPolicy(r -> r.policy(ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN))
                // La app no usa camara, microfono, ubicacion ni pagos del navegador: quedan apagados.
                .addHeaderWriter(new StaticHeadersWriter("Permissions-Policy",
                        "camera=(), microphone=(), geolocation=(), payment=(), usb=()"))
                // Siempre por HTTPS durante un año (solo se envia cuando la conexion ya es segura: en la nube).
                .httpStrictTransportSecurity(hsts -> hsts.includeSubDomains(true).maxAgeInSeconds(31536000))
                .frameOptions(opciones -> opciones.disable())
                .addHeaderWriter(new DelegatingRequestMatcherHeaderWriter(new NegatedRequestMatcher(PAGINAS_SIN_CONEXION),
                        new XFrameOptionsHeaderWriter(XFrameOptionsMode.DENY)))
                .addHeaderWriter(new DelegatingRequestMatcherHeaderWriter(PAGINAS_SIN_CONEXION,
                        new XFrameOptionsHeaderWriter(XFrameOptionsMode.SAMEORIGIN))));
    }
}
