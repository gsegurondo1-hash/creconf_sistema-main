package com.creconf.backend.seguridad;

import com.creconf.backend.IntegracionBase;
import com.creconf.backend.RelojDePrueba;
import com.creconf.backend.dto.Mfa;
import com.creconf.backend.exception.ReglaDeNegocioException;
import com.creconf.backend.service.MfaService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** V28: verificacion en dos pasos (codigo de 6 digitos de una app del celular). */
class MfaIT extends IntegracionBase {

    @Autowired
    MfaService mfa;
    @Autowired
    RelojDePrueba reloj;
    @Autowired
    jakarta.persistence.EntityManager em;

    @AfterEach
    void restablecerReloj() {
        reloj.restablecer();
    }

    private String codigoAhora(Mfa.Activacion a) {
        return Totp.codigo(a.secreto().replace(" ", ""), Totp.paso(reloj.instant()));
    }

    private Mfa.Activacion activada(Integer idUsuario) {
        Mfa.Activacion a = mfa.iniciarActivacion(idUsuario);
        mfa.activar(idUsuario, codigoAhora(a));
        reloj.adelantar(Duration.ofSeconds(90)); // el codigo usado al activar ya no sirve; pasan 3 pasos
        return a;
    }

    @Test
    void activar_conElCodigoDeLaApp_yElSecretoQuedaCifrado() {
        Integer id = idUsuarioPorEmail(VENTAS);
        assertThat(mfa.disponible()).isTrue();
        Mfa.Activacion a = mfa.iniciarActivacion(id);
        assertThat(a.uri()).startsWith("otpauth://totp/CRECONF:ventas%40creconf.com?secret=")
                .contains("&issuer=CRECONF");

        assertThatThrownBy(() -> mfa.activar(id, "000000")).isInstanceOf(ReglaDeNegocioException.class);
        mfa.activar(id, codigoAhora(a));
        assertThat(mfa.activa(id)).isTrue();

        String guardado = jdbc.queryForObject("SELECT mfa_secreto FROM usuario WHERE id_usuario = ?", String.class, id);
        assertThat(guardado).startsWith("v1:").doesNotContain(a.secreto().replace(" ", ""));
        // ni el secreto ni el ultimo codigo entran a la bitacora
        assertThat(jdbc.queryForList("SELECT COALESCE(datos_nuevos::text, '') FROM bitacora WHERE tabla_afectada = 'usuario'",
                String.class)).noneMatch(t -> t.contains("mfa_secreto"));
        Integer eventos = jdbc.queryForObject("SELECT COUNT(*) FROM bitacora WHERE accion = 'SEGURIDAD' "
                + "AND datos_nuevos::text LIKE '%Activó la verificación en dos pasos%'", Integer.class);
        assertThat(eventos).isPositive();
    }

    @Test
    void alEntrar_elCodigoCorrectoSirveUnaSolaVez_yLosErroresCuentanComoIntentos() {
        Integer id = idUsuarioPorEmail(VENTAS);
        Mfa.Activacion a = activada(id);

        String codigo = codigoAhora(a);
        assertThat(mfa.verificarAlEntrar(id, codigo)).isTrue();
        assertThat(mfa.verificarAlEntrar(id, codigo)).as("el mismo codigo no sirve dos veces").isFalse();
        assertThat(mfa.verificarAlEntrar(id, "123")).isFalse();

        em.flush();
        Integer intentos = jdbc.queryForObject("SELECT intentos_fallidos FROM usuario WHERE id_usuario = ?", Integer.class, id);
        assertThat(intentos).isEqualTo(2);
    }

    @Test
    void sinVerificacionActiva_entraSinCodigo() {
        assertThat(mfa.verificarAlEntrar(idUsuarioPorEmail(DISENO), null)).isTrue();
    }

    @Test
    void desactivar_pideUnCodigo_yElAdministradorPuedeQuitarla() {
        Integer ventas = idUsuarioPorEmail(VENTAS);
        Mfa.Activacion a = activada(ventas);
        assertThatThrownBy(() -> mfa.desactivar(ventas, "000000")).isInstanceOf(ReglaDeNegocioException.class);
        mfa.desactivar(ventas, codigoAhora(a));
        assertThat(mfa.activa(ventas)).isFalse();
        assertThat(jdbc.queryForObject("SELECT mfa_secreto FROM usuario WHERE id_usuario = ?", String.class, ventas)).isNull();

        reloj.restablecer();
        activada(ventas);
        assertThatThrownBy(() -> mfa.quitar(idUsuarioPorEmail(DISENO), ventas))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("Solo un Administrador");
        mfa.quitar(idUsuarioPorEmail(ADMIN), ventas);
        assertThat(mfa.activa(ventas)).isFalse();
    }
}
