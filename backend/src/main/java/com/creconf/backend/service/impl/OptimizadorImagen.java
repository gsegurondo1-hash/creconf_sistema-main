package com.creconf.backend.service.impl;

import com.creconf.backend.config.ArchivosProperties;
import com.creconf.backend.exception.ReglaDeNegocioException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;
import java.util.Locale;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

/**
 * Optimiza una imagen ANTES de guardarla (Supabase cobra y limita por espacio y descarga):
 * <ol>
 *   <li>Endereza las fotos del celular segun su orientacion EXIF (si no, saldrian giradas).</li>
 *   <li>Achica a {@code creconf.archivos.imagen.max-lado} px el lado mas largo (2000 por defecto).</li>
 *   <li>Comprime: JPEG con calidad 0.85 si no tiene transparencia; PNG si la tiene (logos, diseños).</li>
 *   <li>Quita los metadatos (EXIF, ubicacion GPS de la foto): privacidad del cliente.</li>
 * </ol>
 * Solo se queda con el resultado si es mas liviano (o si hubo que girarla o achicarla). WebP y las
 * imagenes que Java no sabe leer (p. ej. JPEG CMYK) se guardan tal cual: nunca se pierde una subida.
 * Una imagen a la vez, para no agotar la memoria del servidor (512 MB en Render): una foto de 30 MP
 * ocupa ~120 MB mientras se procesa.
 */
@Slf4j
@Component
class OptimizadorImagen {

    record Resultado(byte[] datos, ArchivoServiceImpl.TipoImagen tipo) {
    }

    private final ArchivosProperties.Imagen config;
    private final Semaphore turnos = new Semaphore(1);

    OptimizadorImagen(ArchivosProperties propiedades) {
        this.config = propiedades.getImagen();
    }

    Resultado optimizar(byte[] original, ArchivoServiceImpl.TipoImagen tipo) {
        if (tipo == ArchivoServiceImpl.TipoImagen.WEBP) {
            return new Resultado(original, tipo); // Java no lee WebP sin librerias extra: se guarda tal cual
        }
        boolean turno = false;
        try {
            turno = turnos.tryAcquire(30, TimeUnit.SECONDS);
            BufferedImage img = leer(original);
            if (img == null) {
                return new Resultado(original, tipo);
            }
            int orientacion = tipo == ArchivoServiceImpl.TipoImagen.JPEG ? orientacionExif(original) : 1;
            BufferedImage derecha = enderezar(img, orientacion);
            BufferedImage chica = achicar(derecha, config.getMaxLado());
            boolean cambioForma = orientacion != 1 || chica != derecha;

            boolean transparente = tieneTransparencia(chica);
            byte[] salida = transparente ? png(chica) : jpeg(chica, config.getCalidad());
            ArchivoServiceImpl.TipoImagen tipoSalida = transparente ? ArchivoServiceImpl.TipoImagen.PNG
                    : ArchivoServiceImpl.TipoImagen.JPEG;
            if (!cambioForma && salida.length >= original.length) {
                return new Resultado(original, tipo); // ya estaba optimizada
            }
            log.debug("Imagen optimizada: {} KB -> {} KB ({}x{})", original.length / 1024, salida.length / 1024,
                    chica.getWidth(), chica.getHeight());
            return new Resultado(salida, tipoSalida);
        } catch (ReglaDeNegocioException e) {
            throw e;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new Resultado(original, tipo);
        } catch (IOException | RuntimeException | OutOfMemoryError e) {
            log.warn("No se pudo optimizar la imagen ({}); se guarda tal cual", e.toString());
            return new Resultado(original, tipo);
        } finally {
            if (turno) {
                turnos.release();
            }
        }
    }

    /** Lee la imagen; antes revisa sus medidas para no reventar la memoria con una imagen gigante. */
    private BufferedImage leer(byte[] datos) throws IOException {
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(datos))) {
            Iterator<ImageReader> lectores = ImageIO.getImageReaders(in);
            if (!lectores.hasNext()) {
                return null;
            }
            ImageReader lector = lectores.next();
            try {
                lector.setInput(in, true, true);
                long ancho = lector.getWidth(0);
                long alto = lector.getHeight(0);
                if (ancho * alto > config.getMaxMegapixeles() * 1_000_000L) {
                    throw new ReglaDeNegocioException(String.format(Locale.ROOT,
                            "La imagen es demasiado grande (%d × %d píxeles). Envíala en menor resolución.", ancho, alto));
                }
                return lector.read(0);
            } finally {
                lector.dispose();
            }
        }
    }

    // ------------------------------------------------------------------ orientacion EXIF

    /**
     * Orientacion EXIF (1 = normal, 3 = 180°, 6 = 90° a la derecha, 8 = 90° a la izquierda; 2/4/5/7 espejadas)
     * leida directamente del segmento APP1 del JPEG. 1 si no tiene.
     */
    static int orientacionExif(byte[] d) {
        try {
            int i = 2; // despues de FFD8
            while (i + 4 <= d.length && (d[i] & 0xFF) == 0xFF) {
                int marca = d[i + 1] & 0xFF;
                int largo = ((d[i + 2] & 0xFF) << 8) | (d[i + 3] & 0xFF);
                if (marca == 0xDA || marca == 0xD9) {
                    break; // empiezan los datos de la imagen
                }
                if (marca == 0xE1 && i + 10 < d.length && d[i + 4] == 'E' && d[i + 5] == 'x' && d[i + 6] == 'i'
                        && d[i + 7] == 'f') {
                    int tiff = i + 10;
                    boolean intel = d[tiff] == 'I';
                    int ifd = tiff + entero32(d, tiff + 4, intel);
                    int entradas = entero16(d, ifd, intel);
                    for (int k = 0; k < entradas; k++) {
                        int e = ifd + 2 + k * 12;
                        if (e + 10 > d.length) {
                            break;
                        }
                        if (entero16(d, e, intel) == 0x0112) {
                            int o = entero16(d, e + 8, intel);
                            return o >= 1 && o <= 8 ? o : 1;
                        }
                    }
                    return 1;
                }
                i += 2 + largo;
            }
        } catch (RuntimeException e) {
            // EXIF dañado: se trata como normal
        }
        return 1;
    }

    private static int entero16(byte[] d, int i, boolean intel) {
        return intel ? (d[i] & 0xFF) | ((d[i + 1] & 0xFF) << 8) : ((d[i] & 0xFF) << 8) | (d[i + 1] & 0xFF);
    }

    private static int entero32(byte[] d, int i, boolean intel) {
        return intel ? entero16(d, i, true) | (entero16(d, i + 2, true) << 16)
                : (entero16(d, i, false) << 16) | entero16(d, i + 2, false);
    }

    static BufferedImage enderezar(BufferedImage img, int orientacion) {
        if (orientacion <= 1 || orientacion > 8) {
            return img;
        }
        int w = img.getWidth();
        int h = img.getHeight();
        boolean gira = orientacion >= 5; // 5..8 intercambian ancho y alto
        AffineTransform t = new AffineTransform();
        switch (orientacion) {
            case 2 -> { t.translate(w, 0); t.scale(-1, 1); }
            case 3 -> { t.translate(w, h); t.rotate(Math.PI); }
            case 4 -> { t.translate(0, h); t.scale(1, -1); }
            case 5 -> t.setTransform(0, 1, 1, 0, 0, 0);       // transpuesta: x' = y, y' = x
            case 6 -> { t.translate(h, 0); t.rotate(Math.PI / 2); }
            case 7 -> t.setTransform(0, -1, -1, 0, h, w);     // transversa: x' = h - y, y' = w - x
            case 8 -> { t.translate(0, w); t.rotate(3 * Math.PI / 2); }
            default -> { }
        }
        BufferedImage salida = new BufferedImage(gira ? h : w, gira ? w : h, tipoDe(img));
        Graphics2D g = salida.createGraphics();
        g.drawImage(img, t, null);
        g.dispose();
        return salida;
    }

    // ------------------------------------------------------------------ tamaño y formato

    /** Achica por mitades (buena calidad y rapido) hasta que el lado mas largo sea maxLado. */
    static BufferedImage achicar(BufferedImage img, int maxLado) {
        int w = img.getWidth();
        int h = img.getHeight();
        if (Math.max(w, h) <= maxLado) {
            return img;
        }
        double escala = (double) maxLado / Math.max(w, h);
        int finalW = Math.max(1, (int) Math.round(w * escala));
        int finalH = Math.max(1, (int) Math.round(h * escala));
        BufferedImage actual = img;
        while (w / 2 >= finalW && h / 2 >= finalH) {
            w /= 2;
            h /= 2;
            actual = dibujar(actual, w, h);
        }
        return w == finalW && h == finalH ? actual : dibujar(actual, finalW, finalH);
    }

    private static BufferedImage dibujar(BufferedImage img, int w, int h) {
        BufferedImage salida = new BufferedImage(w, h, tipoDe(img));
        Graphics2D g = salida.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.drawImage(img, 0, 0, w, h, null);
        g.dispose();
        return salida;
    }

    private static int tipoDe(BufferedImage img) {
        return img.getColorModel().hasAlpha() ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB;
    }

    /** true solo si de verdad hay algun pixel transparente (muchos PNG tienen canal alfa sin usarlo). */
    static boolean tieneTransparencia(BufferedImage img) {
        if (!img.getColorModel().hasAlpha()) {
            return false;
        }
        int[] fila = new int[img.getWidth()];
        for (int y = 0; y < img.getHeight(); y++) {
            img.getRGB(0, y, img.getWidth(), 1, fila, 0, img.getWidth());
            for (int p : fila) {
                if ((p >>> 24) != 0xFF) {
                    return true;
                }
            }
        }
        return false;
    }

    private static byte[] png(BufferedImage img) throws IOException {
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        ImageIO.write(img, "png", salida);
        return salida.toByteArray();
    }

    private static byte[] jpeg(BufferedImage img, float calidad) throws IOException {
        BufferedImage rgb = img;
        if (img.getType() != BufferedImage.TYPE_INT_RGB) { // JPEG no admite alfa: fondo blanco
            rgb = new BufferedImage(img.getWidth(), img.getHeight(), BufferedImage.TYPE_INT_RGB);
            Graphics2D g = rgb.createGraphics();
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, img.getWidth(), img.getHeight());
            g.drawImage(img, 0, 0, null);
            g.dispose();
        }
        ImageWriter escritor = ImageIO.getImageWritersByFormatName("jpeg").next();
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        try (ImageOutputStream out = ImageIO.createImageOutputStream(salida)) {
            escritor.setOutput(out);
            ImageWriteParam p = escritor.getDefaultWriteParam();
            p.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            p.setCompressionQuality(Math.max(0.3f, Math.min(1f, calidad)));
            if (p.canWriteProgressive()) {
                p.setProgressiveMode(ImageWriteParam.MODE_DEFAULT); // se ve de a poco en conexiones lentas
            }
            escritor.write(null, new IIOImage(rgb, null, null), p);
        } finally {
            escritor.dispose();
        }
        return salida.toByteArray();
    }
}
