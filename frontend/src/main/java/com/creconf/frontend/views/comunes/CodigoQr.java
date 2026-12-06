package com.creconf.frontend.views.comunes;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.server.StreamResource;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Map;

/**
 * V28: codigo QR dibujado en el servidor (sin servicios externos: el secreto de la verificacion en dos
 * pasos nunca sale de la app). Siempre negro sobre blanco para que la camara lo lea, tambien en tema oscuro.
 */
public final class CodigoQr {

    private CodigoQr() {
    }

    public static Image imagen(String texto, String descripcion) {
        byte[] png = png(texto, 240);
        Image img = new Image(new StreamResource("codigo-qr.png", () -> new ByteArrayInputStream(png)), descripcion);
        img.addClassName("codigo-qr");
        return img;
    }

    static byte[] png(String texto, int lado) {
        try {
            BitMatrix m = new QRCodeWriter().encode(texto, BarcodeFormat.QR_CODE, lado, lado,
                    Map.of(EncodeHintType.MARGIN, 2, EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M));
            BufferedImage img = new BufferedImage(m.getWidth(), m.getHeight(), BufferedImage.TYPE_BYTE_BINARY);
            for (int y = 0; y < m.getHeight(); y++) {
                for (int x = 0; x < m.getWidth(); x++) {
                    img.setRGB(x, y, m.get(x, y) ? 0x000000 : 0xFFFFFF);
                }
            }
            ByteArrayOutputStream salida = new ByteArrayOutputStream();
            ImageIO.write(img, "png", salida);
            return salida.toByteArray();
        } catch (WriterException e) {
            throw new IllegalStateException("No se pudo dibujar el codigo QR", e);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
