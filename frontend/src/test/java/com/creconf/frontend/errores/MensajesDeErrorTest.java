package com.creconf.frontend.errores;

import com.creconf.backend.dto.ClienteRequest;
import com.creconf.backend.exception.DuplicadoException;
import com.creconf.backend.exception.RecursoNoEncontradoException;
import com.creconf.backend.exception.ReglaDeNegocioException;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;

class MensajesDeErrorTest {

    @Test
    void erroresDeNegocio_seMuestranTalCual() {
        assertThat(MensajesDeError.para(new ReglaDeNegocioException("No se puede cancelar un pedido en producción")))
                .isEqualTo("No se puede cancelar un pedido en producción");
        assertThat(MensajesDeError.para(new DuplicadoException("Ya existe el usuario 'ventas'")))
                .isEqualTo("Ya existe el usuario 'ventas'");
        assertThat(MensajesDeError.para(new RecursoNoEncontradoException("Pedido no encontrado: 9")))
                .isEqualTo("Pedido no encontrado: 9");
    }

    @Test
    void seEncuentranAunqueVenganEnvueltos() {
        var envuelto = new RuntimeException("Vaadin: error en el listener",
                new IllegalStateException(new ReglaDeNegocioException("Saldo pendiente: Bs 100,00")));
        assertThat(MensajesDeError.deNegocio(envuelto)).contains("Saldo pendiente: Bs 100,00");
    }

    @Test
    void validaciones_nombranElCampo() {
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
        var violaciones = validator.validate(new ClienteRequest("Juan", null, " ", "Santa Cruz", null));
        String mensaje = MensajesDeError.para(new ConstraintViolationException(violaciones));
        assertThat(mensaje).startsWith("Revisa los datos: ").contains("nroDocumento");
    }

    @Test
    void reglaDeUnTriggerDeLaBd_muestraSoloSuMensaje() {
        var sql = new SQLException("ERROR: No hay stock suficiente de Tela Dry-Fit Azul\n  Where: PL/pgSQL function", "P0001");
        assertThat(MensajesDeError.para(new RuntimeException("could not execute statement", sql)))
                .isEqualTo("No hay stock suficiente de Tela Dry-Fit Azul");
    }

    @Test
    void sinPermiso_yFallosInesperados() {
        assertThat(MensajesDeError.para(new AccessDeniedException("denied"))).contains("No tienes permiso");
        assertThat(MensajesDeError.deNegocio(new NullPointerException())).isEmpty();
        assertThat(MensajesDeError.para(new NullPointerException())).isEqualTo(MensajesDeError.INESPERADO);
        // un error de conexion de la BD (otro SQLSTATE) no se muestra al usuario
        assertThat(MensajesDeError.deNegocio(new SQLException("Connection refused", "08001"))).isEmpty();
    }
}
