package com.creconf.frontend.views.comunes;

import com.creconf.backend.dto.ClienteRequest;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.binder.ValidationException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Los formularios enlazan los campos directamente a los DTO (records) del
 * backend: las validaciones (@NotBlank, @Size...) se muestran en el campo
 * antes de llamar al servicio. Esta prueba fija ese comportamiento.
 */
class FormularioRecordTest {

    private final TextField nombre = new TextField();
    private final TextField telefono = new TextField();
    private final TextField documento = new TextField();
    private final TextField ciudad = new TextField();
    private final DatePicker cumpleanos = new DatePicker();
    private final FormularioDto<ClienteRequest> binder = new FormularioDto<>(ClienteRequest.class);

    FormularioRecordTest() {
        binder.enlazar(nombre, "nombre");
        binder.enlazar(telefono, "telefono");
        binder.enlazar(documento, "nroDocumento");
        binder.enlazar(ciudad, "ciudad");
        binder.enlazar(cumpleanos, "fechaNacimiento");
    }

    @Test
    void escribeElRecord_yLeeUnoExistenteParaEditar() throws ValidationException {
        binder.readRecord(new ClienteRequest("Club Oriente", "591-7", "123", "Santa Cruz", null));
        assertThat(nombre.getValue()).isEqualTo("Club Oriente");
        assertThat(nombre.isReadOnly()).isFalse();

        ciudad.setValue("La Paz");
        ClienteRequest r = binder.writeRecord();
        assertThat(r).isEqualTo(new ClienteRequest("Club Oriente", "591-7", "123", "La Paz", null));
    }

    @Test
    void marcaObligatoriosSegunElDto() {
        assertThat(nombre.isRequiredIndicatorVisible()).isTrue();    // @NotBlank
        assertThat(documento.isRequiredIndicatorVisible()).isTrue(); // @NotBlank
        assertThat(telefono.isRequiredIndicatorVisible()).isFalse(); // solo @Size
    }

    @Test
    void formularioParcial_validaSoloLosCamposVisibles() {
        var monto = new com.vaadin.flow.component.textfield.BigDecimalField();
        var metodo = new TextField();
        var pago = new FormularioDto<>(com.creconf.backend.dto.PagoRequest.class);
        pago.enlazar(monto, "montoPagado");
        pago.enlazar(metodo, "metodoPago");

        monto.setValue(java.math.BigDecimal.ZERO);          // @DecimalMin 0.01
        metodo.setValue("Tarjeta");                          // @Pattern Efectivo|QR
        assertThat(pago.valido()).isFalse();
        assertThat(monto.isInvalid()).isTrue();
        assertThat(metodo.isInvalid()).isTrue();

        monto.setValue(new java.math.BigDecimal("150.50"));
        metodo.setValue("QR");
        assertThat(pago.valido()).isTrue();
    }

    @Test
    void lasValidacionesDelDto_marcanElCampo() {
        nombre.setValue("Juan");
        ciudad.setValue("Santa Cruz");
        documento.setValue(" ");
        assertThatThrownBy(binder::writeRecord).isInstanceOf(ValidationException.class);
        assertThat(documento.isInvalid()).isTrue();
        assertThat(nombre.isInvalid()).isFalse();
    }
}
