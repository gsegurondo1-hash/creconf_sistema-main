package com.creconf.backend.service.impl;

import com.creconf.backend.config.ArchivosProperties;
import com.creconf.backend.exception.ReglaDeNegocioException;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Optimizacion de imagenes antes de guardarlas (Supabase): enderezar, achicar, comprimir. */
class OptimizadorImagenTest {

    private final OptimizadorImagen optimizador = new OptimizadorImagen(new ArchivosProperties());

    /** Foto "real" (con ruido, como una foto del celular) de w x h. */
    private static BufferedImage foto(int w, int h) {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Random r = new Random(7);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int v = (x * 255 / w + r.nextInt(40)) & 0xFF;
                img.setRGB(x, y, (v << 16) | ((y * 255 / h) << 8) | r.nextInt(256));
            }
        }
        return img;
    }

    private static byte[] codificar(BufferedImage img, String formato) throws IOException {
        ByteArrayOutputStream s = new ByteArrayOutputStream();
        ImageIO.write(img, formato, s);
        return s.toByteArray();
    }

    private static BufferedImage leer(byte[] d) throws IOException {
        return ImageIO.read(new ByteArrayInputStream(d));
    }

    @Test
    void fotoGrande_seAchicaA2000px_yPesaMenos() throws IOException {
        byte[] original = codificar(foto(3000, 2000), "png"); // un PNG de foto: muy pesado
        var r = optimizador.optimizar(original, ArchivoServiceImpl.TipoImagen.PNG);
        BufferedImage img = leer(r.datos());
        assertThat(Math.max(img.getWidth(), img.getHeight())).isEqualTo(2000);
        assertThat(img.getHeight()).isEqualTo(1333);
        assertThat(r.tipo()).isEqualTo(ArchivoServiceImpl.TipoImagen.JPEG); // sin transparencia: JPEG
        assertThat(r.datos().length).isLessThan(original.length / 3);
    }

    @Test
    void conTransparencia_siguePng() throws IOException {
        BufferedImage logo = new BufferedImage(400, 300, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = logo.createGraphics();
        g.setColor(new Color(108, 0, 135));
        g.fillOval(50, 50, 300, 200); // el resto queda transparente
        g.dispose();
        var r = optimizador.optimizar(codificar(logo, "png"), ArchivoServiceImpl.TipoImagen.PNG);
        assertThat(r.tipo()).isEqualTo(ArchivoServiceImpl.TipoImagen.PNG);
        assertThat(leer(r.datos()).getColorModel().hasAlpha()).isTrue();
    }

    @Test
    void imagenChicaYaLiviana_seGuardaTalCual() throws IOException {
        byte[] original = codificar(new BufferedImage(40, 40, BufferedImage.TYPE_INT_RGB), "png"); // negra: pesa poco
        var r = optimizador.optimizar(original, ArchivoServiceImpl.TipoImagen.PNG);
        assertThat(r.datos()).isSameAs(original);
    }

    @Test
    void webpYArchivosIlegibles_noSeTocan() {
        byte[] webp = "RIFF\0\0\0\0WEBPVP8 ".getBytes();
        assertThat(optimizador.optimizar(webp, ArchivoServiceImpl.TipoImagen.WEBP).datos()).isSameAs(webp);
        byte[] roto = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 1, 2, 3};
        assertThat(optimizador.optimizar(roto, ArchivoServiceImpl.TipoImagen.JPEG).datos()).isSameAs(roto);
    }

    @Test
    void demasiadosMegapixeles_seRechazaConMensajeClaro() throws IOException {
        ArchivosProperties p = new ArchivosProperties();
        p.getImagen().setMaxMegapixeles(1);
        var estricto = new OptimizadorImagen(p);
        byte[] grande = codificar(new BufferedImage(1500, 1000, BufferedImage.TYPE_INT_RGB), "png");
        assertThatThrownBy(() -> estricto.optimizar(grande, ArchivoServiceImpl.TipoImagen.PNG))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("1500 × 1000");
    }

    @Test
    void orientacionExif_seLeeYSeEndereza() {
        // JPEG minimo con APP1 Exif (Motorola) cuya orientacion es 6 = girar 90° a la derecha
        byte[] exif = {
                (byte) 0xFF, (byte) 0xD8,
                (byte) 0xFF, (byte) 0xE1, 0x00, 0x22, 'E', 'x', 'i', 'f', 0, 0,
                'M', 'M', 0x00, 0x2A, 0x00, 0x00, 0x00, 0x08,      // TIFF big-endian, IFD0 en 8
                0x00, 0x01,                                          // 1 entrada
                0x01, 0x12, 0x00, 0x03, 0x00, 0x00, 0x00, 0x01, 0x00, 0x06, 0x00, 0x00, // Orientation = 6
                0x00, 0x00, 0x00, 0x00,
                (byte) 0xFF, (byte) 0xD9};
        assertThat(OptimizadorImagen.orientacionExif(exif)).isEqualTo(6);
        assertThat(OptimizadorImagen.orientacionExif(new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xD9})).isEqualTo(1);

        // foto horizontal 40x20 con el punto rojo arriba a la izquierda
        BufferedImage img = new BufferedImage(40, 20, BufferedImage.TYPE_INT_RGB);
        img.setRGB(0, 0, 0xFF0000);
        BufferedImage derecha = OptimizadorImagen.enderezar(img, 6);
        assertThat(derecha.getWidth()).isEqualTo(20);
        assertThat(derecha.getHeight()).isEqualTo(40);
        assertThat(derecha.getRGB(19, 0) & 0xFFFFFF).isEqualTo(0xFF0000); // 90° a la derecha: pasa arriba a la derecha
        for (int o = 1; o <= 8; o++) {
            BufferedImage e = OptimizadorImagen.enderezar(img, o);
            assertThat(e.getWidth() * e.getHeight()).isEqualTo(800);
            int rojos = 0;
            for (int y = 0; y < e.getHeight(); y++) {
                for (int x = 0; x < e.getWidth(); x++) {
                    rojos += (e.getRGB(x, y) & 0xFFFFFF) == 0xFF0000 ? 1 : 0;
                }
            }
            assertThat(rojos).as("orientacion %d conserva el pixel", o).isEqualTo(1);
        }
    }
}
