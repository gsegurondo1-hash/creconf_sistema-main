package com.creconf.frontend.views.comunes;

import com.creconf.backend.dto.Archivos;
import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.ClientCallable;
import com.vaadin.flow.component.DetachEvent;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.upload.Upload;
import com.vaadin.flow.component.upload.UploadI18N;
import com.vaadin.flow.component.upload.receivers.MemoryBuffer;
import com.vaadin.flow.server.StreamResource;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Base64;
import java.util.List;
import java.util.Locale;

/**
 * Campo para una imagen (comprobante, pauta, muestra): se sube con el boton, se arrastra
 * encima o se pega con Ctrl+V (captura de WhatsApp, recorte de pantalla). Muestra la vista
 * previa y deja quitarla. El valor ({@link #getValor()}) es null si no hay imagen.
 *
 * Aqui solo se revisa lo basico para avisar rapido; la regla de verdad (solo PNG, JPG o WebP
 * reconocidos por su contenido, tamaño maximo) esta en ArchivoService.
 */
public class CampoImagen extends Div {

    private static final List<String> TIPOS = List.of("image/png", "image/jpeg", "image/webp");

    private final int maxMb;
    private final MemoryBuffer buffer = new MemoryBuffer();
    private final Upload upload = new Upload(buffer);
    private final Div vista = new Div();
    private final Span error = new Span();
    private Archivos.Subido valor;

    public CampoImagen(String etiqueta, int maxMb) {
        this.maxMb = maxMb;
        addClassName("campo-imagen");

        Span titulo = new Span(etiqueta);
        titulo.addClassName("campo-imagen-etiqueta");
        Span ayuda = new Span("Súbela, arrástrala aquí o pégala con Ctrl+V. PNG, JPG o WebP, hasta " + maxMb + " MB.");
        ayuda.addClassName("texto-ayuda");

        upload.setAcceptedFileTypes(TIPOS.toArray(String[]::new));
        upload.setMaxFiles(1);
        upload.setMaxFileSize(maxMb * 1024 * 1024);
        upload.setDropAllowed(true);
        upload.setI18n(i18n(maxMb));
        upload.addSucceededListener(e -> {
            try {
                poner(new Archivos.Subido(e.getFileName(), e.getMIMEType(), buffer.getInputStream().readAllBytes()));
            } catch (IOException ex) {
                throw new UncheckedIOException(ex);
            }
            upload.clearFileList();
        });
        upload.addFileRejectedListener(e -> mostrarError(e.getErrorMessage()));

        error.addClassName("texto-error");
        error.setVisible(false);
        vista.addClassName("campo-imagen-vista");
        vista.setVisible(false);

        add(titulo, upload, vista, error, ayuda);
    }

    public Archivos.Subido getValor() {
        return valor;
    }

    /** Llamado desde el navegador al pegar una imagen (Ctrl+V). */
    @ClientCallable
    private void pegar(String dataUrl, String tipo, String nombre) {
        if (dataUrl == null || !dataUrl.startsWith("data:")) {
            return;
        }
        byte[] datos = Base64.getDecoder().decode(dataUrl.substring(dataUrl.indexOf(',') + 1));
        String extension = tipo == null ? "" : tipo.substring(tipo.indexOf('/') + 1).toLowerCase(Locale.ROOT);
        poner(new Archivos.Subido(nombre == null || nombre.isBlank() ? "imagen-pegada." + extension : nombre, tipo, datos));
    }

    @ClientCallable
    private void pegadoRechazado(String motivo) {
        mostrarError(motivo);
    }

    private void poner(Archivos.Subido imagen) {
        if (!TIPOS.contains(imagen.tipoMime())) {
            mostrarError("Solo se aceptan imágenes PNG, JPG o WebP");
            return;
        }
        if (imagen.datos().length > maxMb * 1024L * 1024L) {
            mostrarError("La imagen pesa más de " + maxMb + " MB");
            return;
        }
        valor = imagen;
        error.setVisible(false);
        Image img = new Image(new StreamResource("vista-" + System.nanoTime(),
                () -> new ByteArrayInputStream(imagen.datos())), "Vista previa");
        img.addClassName("campo-imagen-miniatura");
        Span nombre = new Span(imagen.nombre() + " · " + tamano(imagen.datos().length));
        nombre.addClassName("texto-ayuda");
        Button quitar = new Button("Quitar", VaadinIcon.TRASH.create(), e -> quitar());
        quitar.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ERROR);
        vista.removeAll();
        vista.add(img, new Div(nombre, quitar));
        vista.setVisible(true);
        upload.setVisible(false);
    }

    /** Deja el campo vacio, listo para otra imagen. */
    public void limpiar() {
        quitar();
    }

    private void quitar() {
        valor = null;
        vista.removeAll();
        vista.setVisible(false);
        upload.setVisible(true);
    }

    private void mostrarError(String texto) {
        error.setText(texto);
        error.setVisible(true);
    }

    private static String tamano(int bytes) {
        return bytes < 1024 * 1024 ? (bytes / 1024) + " KB" : String.format(Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024.0));
    }

    // Ctrl+V: se escucha en toda la pagina mientras el campo esta a la vista (va dentro de un dialogo).
    @Override
    protected void onAttach(AttachEvent evento) {
        super.onAttach(evento);
        getElement().executeJs("""
                const campo = this;
                const max = $0;
                campo._alPegar = (e) => {
                  if (!campo.isConnected || campo.offsetParent === null) return;
                  const items = (e.clipboardData && e.clipboardData.items) || [];
                  for (const item of items) {
                    if (item.kind === 'file' && item.type.startsWith('image/')) {
                      const archivo = item.getAsFile();
                      e.preventDefault();
                      if (archivo.size > max) { campo.$server.pegadoRechazado('La imagen pegada pesa más de ' + Math.round(max / 1048576) + ' MB'); return; }
                      const lector = new FileReader();
                      lector.onload = () => campo.$server.pegar(lector.result, archivo.type, archivo.name);
                      lector.readAsDataURL(archivo);
                      return;
                    }
                  }
                };
                document.addEventListener('paste', campo._alPegar);
                """, maxMb * 1024 * 1024);
    }

    @Override
    protected void onDetach(DetachEvent evento) {
        getElement().executeJs("if (this._alPegar) document.removeEventListener('paste', this._alPegar);");
        super.onDetach(evento);
    }

    private static UploadI18N i18n(int maxMb) {
        UploadI18N i = new UploadI18N();
        i.setDropFiles(new UploadI18N.DropFiles().setOne("Arrastra la imagen aquí").setMany("Arrastra las imágenes aquí"));
        i.setAddFiles(new UploadI18N.AddFiles().setOne("Subir imagen…").setMany("Subir imágenes…"));
        i.setError(new UploadI18N.Error()
                .setTooManyFiles("Solo una imagen.")
                .setFileIsTooBig("La imagen pesa más de " + maxMb + " MB.")
                .setIncorrectFileType("Solo PNG, JPG o WebP."));
        i.setUploading(new UploadI18N.Uploading()
                .setStatus(new UploadI18N.Uploading.Status().setConnecting("Conectando…").setStalled("Detenido")
                        .setProcessing("Procesando…").setHeld("En espera"))
                .setRemainingTime(new UploadI18N.Uploading.RemainingTime().setPrefix("faltan ").setUnknown("calculando…"))
                .setError(new UploadI18N.Uploading.Error().setServerUnavailable("No se pudo subir. Intenta de nuevo.")
                        .setUnexpectedServerError("No se pudo subir. Intenta de nuevo.").setForbidden("No permitido")));
        i.setUnits(new UploadI18N.Units().setSize(List.of("B", "KB", "MB", "GB", "TB", "PB", "EB", "ZB", "YB")));
        return i;
    }
}
