package com.creconf.frontend.views.comunes;

import com.creconf.backend.dto.Exportacion;
import com.creconf.backend.service.ExportacionService;
import com.creconf.frontend.seguridad.UsuarioActual;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.server.StreamResource;

import java.io.ByteArrayInputStream;
import java.util.function.Supplier;

/**
 * Botones "PDF" y "Excel" de una lista o reporte. La tabla se arma AL HACER CLIC con lo que la pantalla
 * muestra en ese momento (mismos filtros). El archivo se genera en el clic (si algo falla, sale el aviso
 * de siempre por ManejadorErrores) y un enlace oculto lo baja con su nombre y la fecha de hoy.
 * El .xlsx se abre en Excel y en Google Sheets (Archivo &gt; Importar, o arrastrarlo a Drive).
 */
public final class Descargas {

    private Descargas() {
    }

    public static Component botones(ExportacionService exportacion, UsuarioActual usuario,
                                    Supplier<Exportacion.Tabla> tabla) {
        Anchor enlace = new Anchor();
        enlace.getElement().setAttribute("download", true);
        // Oculto con el atributo HTML (NO con setVisible(false): Vaadin no manda al navegador los cambios de un
        // componente invisible, y el enlace se quedaria sin direccion)
        enlace.getElement().setAttribute("hidden", true);
        enlace.getElement().setAttribute("aria-hidden", "true");
        enlace.getElement().setAttribute("tabindex", "-1");

        Button pdf = Ui.secundario("PDF", VaadinIcon.FILE_TEXT_O, null);
        pdf.setTooltipText("Descargar en PDF (para imprimir o enviar)");
        Button xlsx = Ui.secundario("Excel", VaadinIcon.FILE_TABLE, null);
        xlsx.setTooltipText("Descargar la hoja de cálculo (.xlsx): se abre en Excel y en Google Sheets");
        pdf.addClickListener(e -> bajar(exportacion, usuario, tabla, Exportacion.Formato.PDF, enlace, pdf));
        xlsx.addClickListener(e -> bajar(exportacion, usuario, tabla, Exportacion.Formato.XLSX, enlace, xlsx));

        HorizontalLayout fila = new HorizontalLayout(pdf, xlsx, enlace);
        fila.setSpacing(true);
        fila.setPadding(false);
        fila.setAlignItems(FlexComponent.Alignment.CENTER);
        fila.addClassName("descargas");
        return fila;
    }

    private static void bajar(ExportacionService exportacion, UsuarioActual usuario,
                              Supplier<Exportacion.Tabla> tabla, Exportacion.Formato formato,
                              Anchor enlace, Button boton) {
        boton.setEnabled(false); // evita dos descargas por doble clic
        try {
            Exportacion.Tabla t = tabla.get();
            byte[] datos = exportacion.exportar(t, formato, usuario.idUsuario());
            StreamResource recurso = new StreamResource(exportacion.nombreArchivo(t.titulo(), formato),
                    () -> new ByteArrayInputStream(datos));
            recurso.setContentType(formato.mime);
            recurso.setCacheTime(0);
            enlace.setHref(recurso); // reemplaza (y libera) el archivo anterior
            enlace.getElement().executeJs("this.click()");
        } finally {
            boton.setEnabled(true);
        }
    }
}
