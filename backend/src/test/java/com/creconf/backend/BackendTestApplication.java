package com.creconf.backend;

import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Arranque minimo SOLO para pruebas del modulo backend. La aplicacion
 * real arranca desde el modulo frontend (CreconfApplication, con Vaadin);
 * aqui basta con la capa de datos y servicios.
 */
@SpringBootApplication
public class BackendTestApplication {
}
