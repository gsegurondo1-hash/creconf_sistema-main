package com.creconf.backend.seguridad;

import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * V28: cifra el secreto de la verificacion en dos pasos antes de guardarlo (AES-256-GCM, un IV al azar
 * por secreto). Asi, aunque alguien copiara la base, no podria generar los codigos. La clave llega por
 * variable de entorno (creconf.seguridad.clave-mfa / MFA_CLAVE) y nunca se guarda en la base.
 */
@Component
public class CifradoSecretos {

    private static final String PREFIJO = "v1:";
    private static final int IV_BYTES = 12;
    private static final int ETIQUETA_BITS = 128;
    private static final SecureRandom AZAR = new SecureRandom();

    private final SecretKeySpec clave;

    public CifradoSecretos(SeguridadProperties propiedades) {
        String base64 = propiedades.getClaveMfa() == null ? "" : propiedades.getClaveMfa().trim();
        if (base64.isEmpty()) {
            this.clave = null;
            return;
        }
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(base64);
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("creconf.seguridad.clave-mfa (MFA_CLAVE) no es Base64 valido");
        }
        if (bytes.length != 32) {
            throw new IllegalStateException("creconf.seguridad.clave-mfa (MFA_CLAVE) debe tener 32 bytes (44 caracteres "
                    + "en Base64); tiene " + bytes.length);
        }
        this.clave = new SecretKeySpec(bytes, "AES");
    }

    /** false si no se configuro la clave: la verificacion en dos pasos no se puede activar. */
    public boolean disponible() {
        return clave != null;
    }

    public String cifrar(String texto) {
        exigirClave();
        try {
            byte[] iv = new byte[IV_BYTES];
            AZAR.nextBytes(iv);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, clave, new GCMParameterSpec(ETIQUETA_BITS, iv));
            byte[] cifrado = c.doFinal(texto.getBytes(StandardCharsets.UTF_8));
            return PREFIJO + Base64.getEncoder().encodeToString(
                    ByteBuffer.allocate(iv.length + cifrado.length).put(iv).put(cifrado).array());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("No se pudo cifrar el secreto", e);
        }
    }

    public String descifrar(String guardado) {
        exigirClave();
        if (guardado == null || !guardado.startsWith(PREFIJO)) {
            throw new IllegalStateException("Secreto guardado con un formato desconocido");
        }
        try {
            byte[] todo = Base64.getDecoder().decode(guardado.substring(PREFIJO.length()));
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, clave, new GCMParameterSpec(ETIQUETA_BITS, todo, 0, IV_BYTES));
            return new String(c.doFinal(todo, IV_BYTES, todo.length - IV_BYTES), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            // Clave cambiada o dato alterado: no se puede usar (hay que volver a activar).
            throw new IllegalStateException("No se pudo descifrar el secreto (cambio MFA_CLAVE?)", e);
        }
    }

    private void exigirClave() {
        if (clave == null) {
            throw new IllegalStateException("Falta configurar creconf.seguridad.clave-mfa (MFA_CLAVE)");
        }
    }
}
