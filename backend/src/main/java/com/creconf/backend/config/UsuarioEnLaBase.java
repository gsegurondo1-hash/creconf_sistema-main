package com.creconf.backend.config;

import com.creconf.backend.seguridad.CuentaCreconf;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.jdbc.datasource.DelegatingDataSource;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;

/**
 * V29: cada vez que la aplicacion toma una conexion le dice a PostgreSQL quien esta conectado
 * (set_config('app.id_usuario', ...)). Asi los triggers de la bitacora guardan el AUTOR de cada
 * cambio de pedidos, clientes, insumos, usuarios y pagos, aunque el cambio venga de cualquier pantalla.
 * Sin sesion (arranque, migraciones, pruebas) queda vacio y el autor se guarda como NULL.
 * El id sale de la sesion de Spring Security, nunca de algo que el usuario escriba.
 */
@Component
public class UsuarioEnLaBase implements BeanPostProcessor {

    @Override
    public Object postProcessAfterInitialization(Object bean, String nombre) {
        if (bean instanceof DataSource ds && !(bean instanceof ConUsuario)) {
            return new ConUsuario(ds);
        }
        return bean;
    }

    /** DataSource que marca cada conexion con el usuario conectado. */
    public static final class ConUsuario extends DelegatingDataSource {

        ConUsuario(DataSource destino) {
            super(destino);
        }

        @Override
        public Connection getConnection() throws SQLException {
            return marcar(super.getConnection());
        }

        @Override
        public Connection getConnection(String usuario, String clave) throws SQLException {
            return marcar(super.getConnection(usuario, clave));
        }

        private static Connection marcar(Connection conexion) throws SQLException {
            try (PreparedStatement ps = conexion.prepareStatement("SELECT set_config('app.id_usuario', ?, false)")) {
                ps.setString(1, idUsuarioActual());
                ps.execute();
            }
            return conexion;
        }

        static String idUsuarioActual() {
            Authentication a = SecurityContextHolder.getContext().getAuthentication();
            return a != null && a.getPrincipal() instanceof CuentaCreconf c && c.getIdUsuario() != null
                    ? String.valueOf(c.getIdUsuario()) : "";
        }
    }
}
