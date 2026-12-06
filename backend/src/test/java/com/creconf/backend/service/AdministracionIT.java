package com.creconf.backend.service;

import com.creconf.backend.IntegracionBase;
import com.creconf.backend.config.TiempoConfig;
import com.creconf.backend.dto.BitacoraResponse;
import com.creconf.backend.dto.UsuarioResponse;
import com.creconf.backend.exception.ReglaDeNegocioException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Fase 5: cuentas (listar, restablecer contraseña, mi perfil) y bitacora con filtros. */
class AdministracionIT extends IntegracionBase {

    @Autowired UsuarioService usuarioService;
    @Autowired BitacoraService bitacoraService;
    @Autowired PasswordEncoder passwordEncoder;

    private final LocalDate hoy = LocalDate.now(TiempoConfig.ZONA_BOLIVIA);

    @Test
    void listarCuentas_incluyeLasCincoConSuUsuario() {
        assertThat(usuarioService.listar()).extracting(UsuarioResponse::username)
                .containsExactly("admin", "ventas", "diseno", "produccion", "almacen");
    }

    @Test
    void restablecerPassword_exigeLaPolitica_yLaNuevaFunciona() {
        Integer id = idUsuarioPorEmail(VENTAS);
        assertThatThrownBy(() -> usuarioService.restablecerPassword(id, "corta"))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("entre 10 y 64 caracteres");

        usuarioService.restablecerPassword(id, "NuevaClave2026");
        String hash = usuarioService.buscarEntidadPorUsername("ventas").getPassword();
        assertThat(passwordEncoder.matches("NuevaClave2026", hash)).isTrue();
        assertThat(passwordEncoder.matches("Ventas123", hash)).isFalse();
    }

    @Test
    void cambiarPassword_tambienExigeLaPolitica() {
        Integer id = idUsuarioPorEmail(DISENO);
        assertThatThrownBy(() -> usuarioService.cambiarPassword(id, "Diseno123", "1234"))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("entre 10 y 64 caracteres");
    }

    @Test
    void miPerfil_actualizaContacto_peroNoElUsuarioNiElCorreo() {
        Integer id = idUsuarioPorEmail(ALMACEN);
        assertThatThrownBy(() -> usuarioService.actualizarPerfil(id, " ", null, null))
                .isInstanceOf(ReglaDeNegocioException.class);

        UsuarioResponse r = usuarioService.actualizarPerfil(id, " Almacén Central ", "591-70000009", "Av. Virgen de Cotoca");
        assertThat(r.nombre()).isEqualTo("Almacén Central");
        assertThat(r.telefono()).isEqualTo("591-70000009");
        assertThat(r.username()).isEqualTo("almacen");
        assertThat(r.email()).isEqualTo(ALMACEN);
    }

    @Test
    void bitacora_filtraPorTablaAccionYFechas() {
        Integer id = idUsuarioPorEmail(PRODUCCION);
        usuarioService.actualizarPerfil(id, "Producción Taller", null, null); // el trigger registra un UPDATE

        var pagina = PageRequest.of(0, 50);
        var eventos = bitacoraService.buscar("usuario", "UPDATE", null, hoy.minusDays(1), hoy.plusDays(1), pagina).getContent();
        assertThat(eventos).isNotEmpty().allMatch(e -> "usuario".equals(e.tablaAfectada()) && "UPDATE".equals(e.accion()));
        BitacoraResponse ultimo = eventos.get(0); // mas reciente primero
        assertThat(ultimo.registroAfectado()).isEqualTo(id);
        assertThat(ultimo.datosNuevos()).containsEntry("nombre", "Producción Taller").doesNotContainKey("password");

        assertThat(bitacoraService.buscar("usuario", null, null, hoy.plusDays(5), hoy.plusDays(6), pagina)).isEmpty();
        assertThat(bitacoraService.tablas()).contains("usuario");
        assertThatThrownBy(() -> bitacoraService.buscar(null, null, null, hoy, hoy.minusDays(1), pagina))
                .isInstanceOf(ReglaDeNegocioException.class);
    }
}
