package com.creconf.backend.service;

import com.creconf.backend.IntegracionBase;
import com.creconf.backend.entity.TemaVisual;
import com.creconf.backend.exception.ReglaDeNegocioException;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Fase 2 del rediseño (V16): tema claro/oscuro guardado por usuario. */
class TemaPreferidoIT extends IntegracionBase {

    @Autowired UsuarioService usuarioService;
    @Autowired EntityManager em;

    @Test
    void porDefecto_todosEmpiezanEnClaro() {
        assertThat(usuarioService.temaPreferido(idUsuarioPorEmail(VENTAS))).isEqualTo(TemaVisual.CLARO);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM usuario WHERE tema_preferido <> 'claro'", Integer.class))
                .isZero();
    }

    @Test
    void cambiarTema_seGuardaPorUsuario_ySinTocarALosDemas() {
        Integer ventas = idUsuarioPorEmail(VENTAS);
        usuarioService.cambiarTema(ventas, TemaVisual.OSCURO);
        em.flush();

        assertThat(usuarioService.temaPreferido(ventas)).isEqualTo(TemaVisual.OSCURO);
        assertThat(jdbc.queryForObject("SELECT tema_preferido FROM usuario WHERE id_usuario = ?", String.class, ventas))
                .isEqualTo("oscuro");
        assertThat(usuarioService.temaPreferido(idUsuarioPorEmail(DISENO))).isEqualTo(TemaVisual.CLARO);

        usuarioService.cambiarTema(ventas, TemaVisual.OSCURO.opuesto());
        assertThat(usuarioService.temaPreferido(ventas)).isEqualTo(TemaVisual.CLARO);
    }

    @Test
    void cambiarTema_noVaALaBitacora() {
        Integer ventas = idUsuarioPorEmail(VENTAS);
        int antes = jdbc.queryForObject("SELECT count(*) FROM bitacora WHERE tabla_afectada = 'usuario'", Integer.class);

        usuarioService.cambiarTema(ventas, TemaVisual.OSCURO);
        em.flush();

        assertThat(jdbc.queryForObject("SELECT count(*) FROM bitacora WHERE tabla_afectada = 'usuario'", Integer.class))
                .isEqualTo(antes);
    }

    @Test
    void otrosCambiosDelUsuario_siguenEnLaBitacora() {
        Integer ventas = idUsuarioPorEmail(VENTAS);
        int antes = jdbc.queryForObject("SELECT count(*) FROM bitacora WHERE tabla_afectada = 'usuario'", Integer.class);

        usuarioService.actualizarPerfil(ventas, "Ventas Centro", "70000000", null);
        em.flush();

        assertThat(jdbc.queryForObject("SELECT count(*) FROM bitacora WHERE tabla_afectada = 'usuario'", Integer.class))
                .isGreaterThan(antes);
    }

    @Test
    void sinTema_esUnErrorClaro_yLaBaseRechazaValoresInventados() {
        Integer ventas = idUsuarioPorEmail(VENTAS);
        assertThatThrownBy(() -> usuarioService.cambiarTema(ventas, null))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("claro u oscuro");
        assertThatThrownBy(() -> jdbc.update("UPDATE usuario SET tema_preferido = 'rosado' WHERE id_usuario = ?", ventas))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
