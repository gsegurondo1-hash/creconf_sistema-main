package com.creconf.backend.seguridad;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** V28: codigos TOTP (RFC 6238) y cifrado del secreto. */
class TotpTest {

    /** Secreto de ejemplo del RFC 6238 ("12345678901234567890" en ASCII). */
    private static final String SECRETO_RFC = Totp.base32("12345678901234567890".getBytes(StandardCharsets.US_ASCII));

    @Test
    void codigosDelRfc6238() {
        assertThat(SECRETO_RFC).isEqualTo("GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ");
        // Valores del Apendice B (8 digitos) recortados a 6
        assertThat(Totp.codigo(SECRETO_RFC, Totp.paso(Instant.ofEpochSecond(59)))).isEqualTo("287082");
        assertThat(Totp.codigo(SECRETO_RFC, Totp.paso(Instant.ofEpochSecond(1111111109)))).isEqualTo("081804");
        assertThat(Totp.codigo(SECRETO_RFC, Totp.paso(Instant.ofEpochSecond(1234567890)))).isEqualTo("005924");
    }

    @Test
    void verificar_aceptaUnPasoDeDiferencia_peroNoUnPasoYaUsado() {
        Instant ahora = Instant.ofEpochSecond(1234567890);
        long paso = Totp.paso(ahora);
        String anterior = Totp.codigo(SECRETO_RFC, paso - 1);
        assertThat(Totp.verificar(SECRETO_RFC, anterior, ahora, -1)).isEqualTo(paso - 1);
        assertThat(Totp.verificar(SECRETO_RFC, "005 924", ahora, -1)).isEqualTo(paso); // con espacio
        assertThat(Totp.verificar(SECRETO_RFC, "005924", ahora, paso)).isEqualTo(-1); // ya usado
        assertThat(Totp.verificar(SECRETO_RFC, Totp.codigo(SECRETO_RFC, paso - 2), ahora, -1)).isEqualTo(-1);
        assertThat(Totp.verificar(SECRETO_RFC, "abcdef", ahora, -1)).isEqualTo(-1);
        assertThat(Totp.verificar(SECRETO_RFC, null, ahora, -1)).isEqualTo(-1);
    }

    @Test
    void secretoNuevoDe160Bits_yIdaYVueltaEnBase32() {
        String s = Totp.nuevoSecreto(new SecureRandom());
        assertThat(s).hasSize(32).matches("[A-Z2-7]+");
        assertThat(Totp.base32(Totp.desdeBase32(s))).isEqualTo(s);
    }

    @Test
    void cifrado_idaYVuelta_yDetectaUnDatoAlterado() {
        SeguridadProperties p = new SeguridadProperties();
        byte[] clave = new byte[32];
        new SecureRandom().nextBytes(clave);
        p.setClaveMfa(Base64.getEncoder().encodeToString(clave));
        CifradoSecretos c = new CifradoSecretos(p);

        String guardado = c.cifrar("SECRETO");
        assertThat(guardado).startsWith("v1:").isNotEqualTo(c.cifrar("SECRETO")); // IV distinto cada vez
        assertThat(c.descifrar(guardado)).isEqualTo("SECRETO");

        char[] t = guardado.toCharArray();
        t[t.length - 3] = t[t.length - 3] == 'A' ? 'B' : 'A';
        assertThatThrownBy(() -> c.descifrar(new String(t))).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void cifrado_sinClave_noEstaDisponible_yUnaClaveMalaSeRechazaAlArrancar() {
        assertThat(new CifradoSecretos(new SeguridadProperties()).disponible()).isFalse();
        SeguridadProperties mala = new SeguridadProperties();
        mala.setClaveMfa(Base64.getEncoder().encodeToString(new byte[16]));
        assertThatThrownBy(() -> new CifradoSecretos(mala)).hasMessageContaining("32 bytes");
    }
}
