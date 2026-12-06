package com.creconf.frontend.views.comunes;

import com.vaadin.flow.component.HasValue;
import com.vaadin.flow.data.binder.BeanValidationBinder;
import com.vaadin.flow.data.binder.Binder;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

/**
 * Binder para los DTO (records) del backend: valida con las anotaciones del
 * DTO (@NotBlank, @Size...) y marca con asterisco los campos obligatorios.
 *
 * <pre>
 * var binder = new FormularioDto&lt;&gt;(ClienteRequest.class);
 * binder.enlazar(nombre, "nombre");
 * ClienteRequest r = binder.writeRecord();   // ValidationException si hay errores
 * </pre>
 */
public class FormularioDto<R> extends BeanValidationBinder<R> {

    private final Class<R> tipo;

    public FormularioDto(Class<R> tipo) {
        super(tipo);
        this.tipo = tipo;
    }

    public <V> Binder.Binding<R, V> enlazar(HasValue<?, V> campo, String propiedad) {
        Binder.Binding<R, V> enlace = forField(campo).bind(propiedad);
        campo.setRequiredIndicatorVisible(esObligatorio(propiedad));
        return enlace;
    }

    /**
     * Valida solo los campos enlazados, con las reglas del DTO, y los marca en
     * rojo si fallan. Sirve cuando el record lleva datos que no son campos
     * (p. ej. idPedido de un pago) y se arma a mano despues.
     */
    public boolean valido() {
        return validate().isOk();
    }

    boolean esObligatorio(String propiedad) {
        try {
            var campo = tipo.getDeclaredField(propiedad);
            return campo.isAnnotationPresent(NotNull.class)
                    || campo.isAnnotationPresent(NotBlank.class)
                    || campo.isAnnotationPresent(NotEmpty.class);
        } catch (NoSuchFieldException e) {
            return false;
        }
    }
}
