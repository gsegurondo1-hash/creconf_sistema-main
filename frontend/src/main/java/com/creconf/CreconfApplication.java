package com.creconf;

import com.creconf.frontend.views.comunes.Tema;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import com.vaadin.flow.component.page.AppShellConfigurator;
import com.vaadin.flow.component.page.Inline;
import com.vaadin.flow.component.page.Viewport;
import com.vaadin.flow.server.AppShellSettings;
import com.vaadin.flow.server.PWA;
import com.vaadin.flow.theme.Theme;

/**
 * Punto de arranque de todo el sistema CRECONF (backend + frontend Vaadin
 * en un solo proceso). Escanea explicitamente los paquetes de
 * com.creconf.backend porque esta clase vive en com.creconf (paquete
 * padre), pero se deja explicito para que quede claro donde busca
 * Spring las entidades y los repositorios.
 */
@SpringBootApplication(scanBasePackages = "com.creconf")
@EnableJpaRepositories(basePackages = "com.creconf.backend.repository")
@EntityScan(basePackages = "com.creconf.backend.entity")
@Theme("creconf")
// Ancho del dispositivo y escala 1. No se bloquea el zoom (sin maximum-scale ni user-scalable=no).
@Viewport("width=device-width, initial-scale=1")
// Instalable como app (PWA). Vaadin genera el manifiesto, el service worker y los iconos de todos
// los tamaños a partir de META-INF/resources/icons/icon.png (el isotipo del logo, ver
// herramientas/icono); sin internet muestra offline.html. themeColor = morado de la marca.
@PWA(name = "CRECONF - Control de Pedidos y Producción", shortName = "CRECONF",
        description = "Pedidos, diseño, producción, inventario y despacho de uniformes",
        themeColor = "#6C0087", backgroundColor = "#ffffff", offlinePath = "offline.html")
public class CreconfApplication implements AppShellConfigurator {

    public static void main(String[] args) {
        SpringApplication.run(CreconfApplication.class, args);
    }

    /** Aplica el tema guardado en el navegador antes de dibujar la pagina (sin parpadeo blanco). */
    @Override
    public void configurePage(AppShellSettings settings) {
        settings.addInlineWithContents(Inline.Position.PREPEND, Tema.SCRIPT_INICIAL, Inline.Wrapping.JAVASCRIPT);
    }
}
