package com.creconf.backend.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Hash de contrasenas. BCryptPasswordEncoder usa el mismo algoritmo que
 * pgcrypto en las migraciones (crypt(pass, gen_salt('bf'))): un hash
 * generado por la BD y uno generado aqui son intercambiables.
 *
 * En el backend viven esto y la busqueda de cuentas para el login
 * (paquete seguridad: CreconfUserDetailsService, Roles). La seguridad HTTP
 * (filtros, pantalla de login, reglas por ruta) esta en el modulo frontend
 * (WebSecurityConfig), que es donde existe el servidor web; asi el backend
 * no depende de la API de servlets y se puede probar por separado.
 */
@Configuration
public class PasswordEncoderConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
