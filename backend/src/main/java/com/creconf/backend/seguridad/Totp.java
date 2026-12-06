package com.creconf.backend.seguridad;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.ByteArrayOutputStream;
import java.net.URLEncoder;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Locale;

/**
 * V28: codigos de 6 digitos que cambian cada 30 segundos (TOTP, RFC 6238, HMAC-SHA1): los mismos que
 * muestran Google Authenticator, Microsoft Authenticator, Authy, etc. Se acepta el codigo del paso
 * actual y el de los vecinos (30 s antes o despues, por si la hora del celular esta un poco corrida), y
 * nunca un paso ya usado (asi un codigo visto por encima del hombro no sirve dos veces).
 */
public final class Totp {

    public static final int DIGITOS = 6;
    public static final long PASO_SEGUNDOS = 30;
    private static final String BASE32 = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";

    private Totp() {
    }

    /** Secreto nuevo de 160 bits en Base32 (lo que se escribe o se escanea en la app del celular). */
    public static String nuevoSecreto(SecureRandom azar) {
        byte[] bytes = new byte[20];
        azar.nextBytes(bytes);
        return base32(bytes);
    }

    public static long paso(Instant ahora) {
        return Math.floorDiv(ahora.getEpochSecond(), PASO_SEGUNDOS);
    }

    /** Codigo de 6 digitos de ese paso. */
    public static String codigo(String secretoBase32, long paso) {
        try {
            Mac mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec(desdeBase32(secretoBase32), "HmacSHA1"));
            byte[] h = mac.doFinal(ByteBuffer.allocate(8).putLong(paso).array());
            int corte = h[h.length - 1] & 0x0F;
            int binario = ((h[corte] & 0x7F) << 24) | ((h[corte + 1] & 0xFF) << 16)
                    | ((h[corte + 2] & 0xFF) << 8) | (h[corte + 3] & 0xFF);
            return String.format(Locale.ROOT, "%06d", binario % 1_000_000);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA1 no disponible", e);
        }
    }

    /**
     * El paso en que calza el codigo (ventana de un paso antes o despues), o -1 si no calza o si ese paso
     * ya se uso (ultimoPasoUsado: -1 si nunca se uso ninguno).
     */
    public static long verificar(String secretoBase32, String codigo, Instant ahora, long ultimoPasoUsado) {
        String limpio = soloNoEspacios(codigo);
        if (limpio.length() != DIGITOS || !limpio.chars().allMatch(c -> c >= '0' && c <= '9')) {
            return -1;
        }
        long actual = paso(ahora);
        for (long p = actual - 1; p <= actual + 1; p++) {
            if (p <= ultimoPasoUsado) {
                continue;
            }
            if (MessageDigest.isEqual(codigo(secretoBase32, p).getBytes(StandardCharsets.US_ASCII),
                    limpio.getBytes(StandardCharsets.US_ASCII))) {
                return p;
            }
        }
        return -1;
    }

    /** Enlace otpauth:// (lo que lleva el codigo QR). */
    public static String uri(String emisor, String cuenta, String secretoBase32) {
        String e = URLEncoder.encode(emisor, StandardCharsets.UTF_8).replace("+", "%20");
        String c = URLEncoder.encode(cuenta, StandardCharsets.UTF_8).replace("+", "%20");
        return "otpauth://totp/" + e + ":" + c + "?secret=" + secretoBase32 + "&issuer=" + e
                + "&algorithm=SHA1&digits=" + DIGITOS + "&period=" + PASO_SEGUNDOS;
    }

    static String base32(byte[] datos) {
        StringBuilder sb = new StringBuilder();
        int buffer = 0;
        int bits = 0;
        for (byte b : datos) {
            buffer = (buffer << 8) | (b & 0xFF);
            bits += 8;
            while (bits >= 5) {
                sb.append(BASE32.charAt((buffer >> (bits - 5)) & 31));
                bits -= 5;
            }
        }
        if (bits > 0) {
            sb.append(BASE32.charAt((buffer << (5 - bits)) & 31));
        }
        return sb.toString();
    }

    static byte[] desdeBase32(String texto) {
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        int buffer = 0;
        int bits = 0;
        for (char ch : soloNoEspacios(texto).toUpperCase(Locale.ROOT).toCharArray()) {
            if (ch == '=' || ch == '-') {
                continue;
            }
            int valor = BASE32.indexOf(ch);
            if (valor < 0) {
                throw new IllegalArgumentException("Secreto Base32 invalido");
            }
            buffer = (buffer << 5) | valor;
            bits += 5;
            if (bits >= 8) {
                salida.write((buffer >> (bits - 8)) & 0xFF);
                bits -= 8;
            }
        }
        return salida.toByteArray();
    }

    private static String soloNoEspacios(String texto) {
        if (texto == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (char ch : texto.toCharArray()) {
            if (!Character.isWhitespace(ch)) {
                sb.append(ch);
            }
        }
        return sb.toString();
    }
}
