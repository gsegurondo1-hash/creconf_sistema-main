package com.creconf.frontend.views.produccion;

import com.creconf.backend.dto.EmpleadoResponse;
import com.creconf.backend.dto.Taller;
import com.creconf.backend.service.EmpleadoService;
import com.creconf.backend.service.TallerService;
import com.creconf.frontend.views.comunes.Selectores;
import com.creconf.frontend.views.comunes.Ui;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.TextArea;

/**
 * Bajada a Atencion al Cliente (planilla COD. 140502): control de calidad cuenta las prendas, marca si
 * el pedido esta completo y elige quien recibe en ATC. Si no esta completo no se baja: queda la
 * observacion de lo que falta. La hora de salida la pone el sistema.
 */
final class BajadaDialogo {

    private BajadaDialogo() {
    }

    static void abrir(TallerService taller, EmpleadoService empleados, Taller.PedidoTaller p, Integer idUsuario,
                      Runnable alGuardar) {
        IntegerField contadas = new IntegerField("Prendas contadas");
        contadas.setMin(0);
        contadas.setHelperText("El pedido tiene " + p.prendas());
        contadas.setValue(p.prendas());
        Checkbox completo = new Checkbox("El pedido está completo y en buen estado", true);
        ComboBox<EmpleadoResponse> recibe = Selectores.empleado(empleados, Selectores.VENTAS, "Recibe en Atención al Cliente");
        recibe.setRequiredIndicatorVisible(true);
        recibe.setWidthFull();
        TextArea obs = new TextArea("Observación");
        obs.setWidthFull();
        obs.setPlaceholder("Si falta algo, anota qué (el pedido no se baja y queda registrado)");

        Runnable ajustar = () -> {
            boolean cuadra = contadas.getValue() != null && contadas.getValue() == p.prendas();
            if (!cuadra && completo.getValue()) {
                completo.setValue(false);
            }
            recibe.setVisible(completo.getValue());
            obs.setRequiredIndicatorVisible(!completo.getValue());
        };
        contadas.addValueChangeListener(e -> ajustar.run());
        completo.addValueChangeListener(e -> ajustar.run());
        ajustar.run();

        VerticalLayout contenido = new VerticalLayout(
                Ui.ayuda(p.cliente() + ". Cuenta las prendas y revisa que esté todo antes de bajarlo."),
                contadas, completo, recibe, obs);
        contenido.setPadding(false);
        Ui.dialogo("Bajar a ATC · " + p.nroHoja(), contenido, "Registrar", () -> {
            if (completo.getValue() && recibe.getValue() == null) {
                recibe.setInvalid(true);
                throw Ui.incompleto();
            }
            if (!completo.getValue() && obs.getValue().isBlank()) {
                obs.setInvalid(true);
                obs.setErrorMessage("Anota qué falta");
                throw Ui.incompleto();
            }
            Taller.Bajada b = taller.bajarAAtc(new Taller.Bajar(p.idPedido(), completo.getValue(), contadas.getValue(),
                    obs.getValue(), completo.getValue() ? recibe.getValue().idEmpleado() : null), idUsuario);
            if (b.completo()) {
                Ui.exito(p.nroHoja() + " bajó a Atención al Cliente: queda «Listo para Despacho»");
            } else {
                Ui.aviso(p.nroHoja() + " no se bajó: quedó registrada la observación");
            }
            alGuardar.run();
        }).addClassName("dialogo-angosto");
    }
}
