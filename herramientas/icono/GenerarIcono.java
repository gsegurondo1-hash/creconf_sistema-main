import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;

/**
 * Genera las imagenes de marca a partir del logo oficial (docs/marca/logo-creconf.jpg,
 * 1200 x 1200, logo blanco y morado sobre negro):
 *
 *   icons/icon.png          512 x 512  isotipo a sangre completa (icono de la app instalada, PWA).
 *                                      Vaadin genera desde aqui todos los tamaños que necesita.
 *   images/isotipo.png      128 x 128  isotipo para el menu lateral y la barra superior.
 *   images/logo-creconf.png            logo completo recortado (fondo negro).
 *   images/isotipo-suave.png  144 x 144  isotipo aclarado (#A271C1) para el inicio de sesion.
 *
 * Uso (desde la raiz del proyecto, con Java 21):
 *   java herramientas/icono/GenerarIcono.java
 *
 * Si cambia el logo, se reemplaza docs/marca/logo-creconf.jpg y se vuelve a correr. Las
 * coordenadas de abajo son las del cuadrado morado en el JPG actual.
 */
public class GenerarIcono {

    static final File ORIGEN = new File("docs/marca/logo-creconf.jpg");
    static final File RECURSOS = new File("frontend/src/main/resources/META-INF/resources");

    /** Cuadrado morado (isotipo) dentro del JPG de 1200 px, con unos px de margen para no tomar el borde negro. */
    static final int ISO_X = 510, ISO_Y = 325, ISO_LADO = 208;
    /** Logo completo (isotipo + palabra CRECONF) con un poco de aire negro alrededor. */
    static final int LOGO_X = 240, LOGO_Y = 264, LOGO_ANCHO = 720, LOGO_ALTO = 528;

    public static void main(String[] args) throws Exception {
        BufferedImage logo = ImageIO.read(ORIGEN);
        if (logo == null || logo.getWidth() != 1200 || logo.getHeight() != 1200) {
            throw new IllegalStateException("Se esperaba un JPG de 1200 x 1200 en " + ORIGEN);
        }
        BufferedImage iso = logo.getSubimage(ISO_X, ISO_Y, ISO_LADO, ISO_LADO);
        escribir(escalar(iso, 512), new File(RECURSOS, "icons/icon.png"));
        escribir(escalar(iso, 128), new File(RECURSOS, "images/isotipo.png"));
        escribir(copia(logo.getSubimage(LOGO_X, LOGO_Y, LOGO_ANCHO, LOGO_ALTO)), new File(RECURSOS, "images/logo-creconf.png"));
        // Inicio de sesion (diseño del usuario en Figma): isotipo aclarado, morado suave #A271C1
        escribir(reteñir(escalar(iso, 144), 0xA271C1), new File(RECURSOS, "images/isotipo-suave.png"));
    }

    /**
     * Cambia el morado del isotipo por otro color y deja el blanco de la doble C como esta.
     * Cada pixel se mezcla entre el color nuevo (morado puro) y blanco segun cuan blanco era.
     */
    static BufferedImage reteñir(BufferedImage origen, int rgb) {
        int r0 = (rgb >> 16) & 0xFF, g0 = (rgb >> 8) & 0xFF, b0 = rgb & 0xFF;
        BufferedImage destino = new BufferedImage(origen.getWidth(), origen.getHeight(), BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < origen.getHeight(); y++) {
            for (int x = 0; x < origen.getWidth(); x++) {
                int p = origen.getRGB(x, y);
                int minimo = Math.min((p >> 16) & 0xFF, Math.min((p >> 8) & 0xFF, p & 0xFF));
                double blanco = minimo / 255.0;     // el morado #6C0087 tiene 0 de verde: 0 = morado, 1 = blanco
                int r = (int) Math.round(r0 + (255 - r0) * blanco);
                int g = (int) Math.round(g0 + (255 - g0) * blanco);
                int b = (int) Math.round(b0 + (255 - b0) * blanco);
                destino.setRGB(x, y, (r << 16) | (g << 8) | b);
            }
        }
        return destino;
    }

    static BufferedImage escalar(BufferedImage origen, int lado) {
        BufferedImage destino = new BufferedImage(lado, lado, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = destino.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.drawImage(origen, 0, 0, lado, lado, null);
        g.dispose();
        return destino;
    }

    static BufferedImage copia(BufferedImage origen) {
        BufferedImage destino = new BufferedImage(origen.getWidth(), origen.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = destino.createGraphics();
        g.drawImage(origen, 0, 0, null);
        g.dispose();
        return destino;
    }

    static void escribir(BufferedImage img, File destino) throws Exception {
        destino.getParentFile().mkdirs();
        ImageIO.write(img, "png", destino);
        System.out.printf("%s (%dx%d)%n", destino, img.getWidth(), img.getHeight());
    }
}
