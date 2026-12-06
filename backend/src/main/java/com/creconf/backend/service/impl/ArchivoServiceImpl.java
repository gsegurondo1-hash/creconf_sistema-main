package com.creconf.backend.service.impl;

import com.creconf.backend.config.ArchivosProperties;
import com.creconf.backend.dto.Archivos;
import com.creconf.backend.entity.Archivo;
import com.creconf.backend.exception.RecursoNoEncontradoException;
import com.creconf.backend.exception.ReglaDeNegocioException;
import com.creconf.backend.repository.ArchivoRepository;
import com.creconf.backend.repository.UsuarioRepository;
import com.creconf.backend.service.AlmacenArchivos;
import com.creconf.backend.service.ArchivoService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Locale;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class ArchivoServiceImpl implements ArchivoService {

    private final ArchivoRepository archivoRepository;
    private final UsuarioRepository usuarioRepository;
    private final AlmacenArchivos almacen;
    private final ArchivosProperties propiedades;
    private final OptimizadorImagen optimizador;
    private final Clock clock;

    /** Tipo real de una imagen, segun sus primeros bytes. */
    enum TipoImagen {
        PNG("image/png", ".png"), JPEG("image/jpeg", ".jpg"), WEBP("image/webp", ".webp");

        final String mime;
        final String extension;

        TipoImagen(String mime, String extension) {
            this.mime = mime;
            this.extension = extension;
        }
    }

    @Override
    public Integer guardarImagen(Archivos.Subido archivo, String carpeta, Integer idUsuario) {
        if (archivo == null || archivo.vacio()) {
            throw new ReglaDeNegocioException("El archivo está vacío");
        }
        if (archivo.datos().length > propiedades.maxBytesImagen()) {
            throw new ReglaDeNegocioException(String.format(Locale.ROOT,
                    "La imagen pesa %.1f MB; el máximo es %d MB. Recórtala o envíala en menor calidad.",
                    archivo.datos().length / (1024.0 * 1024.0), propiedades.getMaxMbImagen()));
        }
        TipoImagen tipo = detectar(archivo.datos());
        if (tipo == null) {
            throw new ReglaDeNegocioException("Solo se aceptan imágenes PNG, JPG o WebP");
        }
        // se endereza, achica y comprime antes de guardar (menos espacio y descargas en Supabase)
        OptimizadorImagen.Resultado r = optimizador.optimizar(archivo.datos(), tipo);
        return guardar(archivo, r.datos(), carpeta, idUsuario, r.tipo().mime, r.tipo().extension);
    }

    @Override
    public Integer guardarHojaDeCalculo(Archivos.Subido archivo, String carpeta, Integer idUsuario) {
        if (archivo == null || archivo.vacio()) {
            throw new ReglaDeNegocioException("El archivo está vacío");
        }
        if (archivo.datos().length > propiedades.maxBytes()) {
            throw new ReglaDeNegocioException(String.format(Locale.ROOT, "El archivo pesa %.1f MB; el máximo es %d MB.",
                    archivo.datos().length / (1024.0 * 1024.0), propiedades.getMaxMb()));
        }
        String[] tipo = detectarHojaDeCalculo(archivo.nombre(), archivo.datos());
        if (tipo == null) {
            throw new ReglaDeNegocioException("Solo se aceptan hojas de cálculo Excel (.xlsx, .xls), LibreOffice (.ods) o .csv");
        }
        return guardar(archivo, archivo.datos(), carpeta, idUsuario, tipo[0], tipo[1]);
    }

    private Integer guardar(Archivos.Subido archivo, byte[] datos, String carpeta, Integer idUsuario, String mime,
                            String extension) {
        LocalDate hoy = LocalDate.now(clock);
        String clave = String.format(Locale.ROOT, "%s/%d/%02d/%s%s", limpiar(carpeta), hoy.getYear(), hoy.getMonthValue(),
                UUID.randomUUID(), extension);
        almacen.guardar(clave, mime, datos);
        borrarSiSeDeshace(clave);

        Archivo a = Archivo.builder()
                .clave(clave)
                .proveedor(almacen.proveedor())
                .nombreOriginal(nombre(archivo.nombre()))
                .tipoMime(mime)
                .tamanoBytes((long) datos.length)
                .subidoPor(idUsuario == null ? null : usuarioRepository.getReferenceById(idUsuario))
                .build();
        return archivoRepository.saveAndFlush(a).getIdArchivo();
    }

    /**
     * [tipo MIME, extension] de una hoja de calculo segun su contenido: .xlsx/.ods son ZIP (PK..),
     * .xls es un documento OLE (D0 CF 11 E0) y .csv es texto sin bytes nulos. Null si no es ninguna.
     */
    static String[] detectarHojaDeCalculo(String nombre, byte[] d) {
        String n = nombre == null ? "" : nombre.toLowerCase(Locale.ROOT);
        boolean zip = d.length >= 4 && d[0] == 'P' && d[1] == 'K' && d[2] == 3 && d[3] == 4;
        if (zip && n.endsWith(".xlsx")) {
            return new String[]{"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", ".xlsx"};
        }
        if (zip && n.endsWith(".ods")) {
            return new String[]{"application/vnd.oasis.opendocument.spreadsheet", ".ods"};
        }
        if (d.length >= 4 && (d[0] & 0xFF) == 0xD0 && (d[1] & 0xFF) == 0xCF && (d[2] & 0xFF) == 0x11 && (d[3] & 0xFF) == 0xE0
                && n.endsWith(".xls")) {
            return new String[]{"application/vnd.ms-excel", ".xls"};
        }
        if (n.endsWith(".csv")) {
            for (byte b : d) {
                if (b == 0) {
                    return null;
                }
            }
            return new String[]{"text/csv", ".csv"};
        }
        return null;
    }

    @Override
    @Transactional(readOnly = true)
    public Archivos.Contenido leer(Integer idArchivo) {
        Archivo a = archivoRepository.findById(idArchivo)
                .orElseThrow(() -> new RecursoNoEncontradoException("Archivo no encontrado: " + idArchivo));
        return new Archivos.Contenido(a.getIdArchivo(), a.getNombreOriginal(), a.getTipoMime(), almacen.leer(a.getClave()));
    }

    static TipoImagen detectar(byte[] d) {
        if (d.length >= 8 && (d[0] & 0xFF) == 0x89 && d[1] == 'P' && d[2] == 'N' && d[3] == 'G') {
            return TipoImagen.PNG;
        }
        if (d.length >= 3 && (d[0] & 0xFF) == 0xFF && (d[1] & 0xFF) == 0xD8 && (d[2] & 0xFF) == 0xFF) {
            return TipoImagen.JPEG;
        }
        if (d.length >= 12 && d[0] == 'R' && d[1] == 'I' && d[2] == 'F' && d[3] == 'F'
                && d[8] == 'W' && d[9] == 'E' && d[10] == 'B' && d[11] == 'P') {
            return TipoImagen.WEBP;
        }
        return null;
    }

    /** Si la operacion que sube el archivo falla, el archivo no queda huerfano en la carpeta o el bucket. */
    private void borrarSiSeDeshace(String clave) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int estado) {
                if (estado == STATUS_ROLLED_BACK) {
                    try {
                        almacen.eliminar(clave);
                    } catch (RuntimeException e) {
                        log.warn("No se pudo borrar el archivo {} tras deshacer la operacion", clave);
                    }
                }
            }
        });
    }

    private static String limpiar(String carpeta) {
        String c = carpeta == null ? "" : carpeta.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9-]", "");
        return c.isEmpty() ? "otros" : c;
    }

    private static String nombre(String original) {
        if (original == null || original.isBlank()) {
            return null;
        }
        String n = original.replaceAll("[\\\\/]", "_").trim();
        return n.length() > 200 ? n.substring(n.length() - 200) : n;
    }
}
