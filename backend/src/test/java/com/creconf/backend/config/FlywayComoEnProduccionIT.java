package com.creconf.backend.config;

import com.creconf.backend.BackendTestApplication;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import javax.sql.DataSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Arranca como en la nube (perfil prod): las migraciones con el usuario DUEÑO (spring.flyway.user) y la app
 * con su propia conexion, envuelta por UsuarioEnLaBase. Si a Flyway le falta spring.flyway.url, Spring Boot
 * intenta copiar la conexion de la app y no sabe ponerle la URL a la envoltura: la app no arranca
 * ("Unable to find suitable method for url", despliegue 8b21ec3). Esta prueba usa las mismas propiedades
 * de Flyway que application-prod.properties.
 */
@SpringBootTest(classes = BackendTestApplication.class, properties = {
        "spring.flyway.url=${spring.datasource.url}",
        "spring.flyway.user=${spring.datasource.username}",
        "spring.flyway.password=${spring.datasource.password}",
        "spring.flyway.init-sqls[0]=SET search_path TO public, extensions"
})
@ActiveProfiles("it")
class FlywayComoEnProduccionIT {

    @Autowired
    Flyway flyway;
    @Autowired
    DataSource dataSourceDeLaApp;

    @Test
    void arrancaConFlywayEnSuPropiaConexion_yLaAppConLaSuya() {
        assertThat(dataSourceDeLaApp).isInstanceOf(UsuarioEnLaBase.ConUsuario.class);
        assertThat(flyway.getConfiguration().getDataSource()).isNotSameAs(dataSourceDeLaApp);
        assertThat(flyway.info().current().getVersion().getVersion()).isEqualTo("31");
    }
}
