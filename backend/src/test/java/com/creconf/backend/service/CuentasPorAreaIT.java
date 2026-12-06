package com.creconf.backend.service;

import com.creconf.backend.IntegracionBase;
import com.creconf.backend.dto.EmpleadoRequest;
import com.creconf.backend.exception.DuplicadoException;
import com.creconf.backend.exception.ReglaDeNegocioException;
import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

/** V11 + V12: exactamente 5 cuentas, una por area, con usuario corto; los clientes no inician sesion. */
class CuentasPorAreaIT extends IntegracionBase {

    @Autowired UsuarioService usuarioService;
    @Autowired PasswordEncoder passwordEncoder;

    /** username -> contraseña inicial (V12). */
    static final Map<String, String> CLAVES_INICIALES = Map.of(
            "admin", "Admin123",
            "ventas", "Ventas123",
            "diseno", "Diseno123",
            "produccion", "Produccion123",
            "almacen", "Almacen123");

    @Test
    void hayExactamenteCincoCuentasHabilitadas_unaPorArea() {
        List<Map<String, Object>> cuentas = jdbc.queryForList("""
                SELECT u.username, u.nombre, u.email, r.nombre AS rol, e.area_responsable
                FROM usuario u
                JOIN rol r ON r.id_rol = u.id_rol
                LEFT JOIN empleado e ON e.id_usuario = u.id_usuario AND e.habilitado
                WHERE u.habilitado
                ORDER BY r.id_rol""");

        assertThat(cuentas)
                .extracting(c -> c.get("username"), c -> c.get("nombre"), c -> c.get("email"),
                        c -> c.get("rol"), c -> c.get("area_responsable"))
                .containsExactly(
                        tuple("admin", "Admin", "admin@creconf.com", "Administrador", "Gerencia"),
                        tuple("ventas", "Ventas", VENTAS, "Asesor", "Ventas"),
                        tuple("diseno", "Diseño", DISENO, "Diseñador", "Diseño"),
                        tuple("produccion", "Producción", PRODUCCION, "Producción", "Producción"),
                        tuple("almacen", "Almacén", ALMACEN, "Almacén", "Almacén"));
    }

    @Test
    void elRolClienteSigueExistiendoSinUsuarios() {
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(u.id_usuario) FROM rol r LEFT JOIN usuario u ON u.id_rol = r.id_rol
                WHERE r.nombre = 'Cliente'""", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM cliente WHERE id_usuario IS NOT NULL", Integer.class))
                .isZero();
    }

    @Test
    void cadaContrasenaInicialFunciona_yEsDistinta() {
        CLAVES_INICIALES.forEach((username, clave) -> {
            String hash = usuarioService.buscarEntidadPorUsername(username).getPassword();
            assertThat(hash).as(username).startsWith("$2a$10$");
            assertThat(passwordEncoder.matches(clave, hash)).as(username).isTrue();
            assertThat(passwordEncoder.matches(clave.toLowerCase(), hash)).as(username + " en minusculas").isFalse();
            CLAVES_INICIALES.values().stream().filter(otra -> !otra.equals(clave))
                    .forEach(otra -> assertThat(passwordEncoder.matches(otra, hash)).as(username + " con " + otra).isFalse());
        });
    }

    @Test
    void crearCuenta_elUsuarioEsObligatorioYUnicoSinDistinguirMayusculas() {
        Integer idAsesor = jdbc.queryForObject("SELECT id_rol FROM rol WHERE nombre = 'Asesor'", Integer.class);

        assertThatThrownBy(() -> empleadoService.registrar(new EmpleadoRequest(idAsesor, " ", "Sin Usuario", null,
                "sin.usuario@creconf.com", "ClavePrueba1", "Indefinido", "Ventas")))
                .isInstanceOf(ConstraintViolationException.class).hasMessageContaining("username");
        assertThatThrownBy(() -> empleadoService.registrar(new EmpleadoRequest(idAsesor, "VENTAS", "Otro", null,
                "otro@creconf.com", "ClavePrueba1", "Indefinido", "Ventas")))
                .isInstanceOf(DuplicadoException.class).hasMessageContaining("ventas");
        assertThatThrownBy(() -> usuarioService.crear(idAsesor, "con espacio", "X", null, "x@creconf.com", "ClavePrueba1", null))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("3 a 30");

        var nuevo = empleadoService.registrar(new EmpleadoRequest(idAsesor, "Maria.Lopez", "María López", null,
                "maria@creconf.com", "ClavePrueba1", "Indefinido", "Ventas"));
        assertThat(nuevo.username()).isEqualTo("maria.lopez"); // se guarda en minusculas
    }

    @Test
    void elCorreoEsUnicoSinDistinguirMayusculas() {
        Integer idAsesor = jdbc.queryForObject("SELECT id_rol FROM rol WHERE nombre = 'Asesor'", Integer.class);

        // Ventas@... choca con ventas@creconf.com (servicio)
        assertThatThrownBy(() -> empleadoService.registrar(new EmpleadoRequest(idAsesor, "otro.ventas", "Otro", null,
                "Ventas@Creconf.com", "ClavePrueba1", "Indefinido", "Ventas")))
                .isInstanceOf(DuplicadoException.class).hasMessageContaining("ventas@creconf.com");

        // El correo se guarda normalizado
        empleadoService.registrar(new EmpleadoRequest(idAsesor, "nueva.persona", "Nueva", null,
                "Nueva.Persona@Creconf.COM", "ClavePrueba1", "Indefinido", "Ventas"));
        assertThat(jdbc.queryForObject("SELECT email FROM usuario WHERE username = 'nueva.persona'", String.class))
                .isEqualTo("nueva.persona@creconf.com");
    }

    @Test
    void laBaseRechazaUnCorreoSinNormalizar() {
        // Por si alguien se salta el servicio: el CHECK de V13.
        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO usuario (id_rol, nombre, email, password, username)
                SELECT id_rol, 'Copia', 'VENTAS@creconf.com', 'x', 'copia.ventas' FROM rol WHERE nombre = 'Asesor'"""))
                .hasMessageContaining("chk_usuario_email_normalizado");
    }

    @Test
    void laBaseRechazaUnCorreoRepetido() {
        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO usuario (id_rol, nombre, email, password, username)
                SELECT id_rol, 'Copia', 'ventas@creconf.com', 'x', 'copia.ventas' FROM rol WHERE nombre = 'Asesor'"""))
                .hasMessageContaining("usuario_email_key");
    }

    @Test
    void laBitacoraNoGuardaLaContrasena() {
        Integer idVentas = idUsuarioPorEmail(VENTAS);
        usuarioService.cambiarPassword(idVentas, "Ventas123", "OtraClave#2026");
        String hashNuevo = usuarioService.buscarEntidadPorUsername("ventas").getPassword();

        // Hubo registro de los cambios (V11, V12 y el de recien), pero sin la contraseña
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM bitacora WHERE tabla_afectada = 'usuario' AND registro_afectado = ?""",
                Integer.class, idVentas)).isGreaterThanOrEqualTo(3);
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM bitacora
                WHERE jsonb_exists(datos_nuevos, 'password') OR jsonb_exists(datos_anteriores, 'password')""",
                Integer.class)).isZero();
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM bitacora b JOIN usuario u
                  ON b.datos_nuevos::TEXT LIKE '%' || u.password || '%'
                  OR b.datos_anteriores::TEXT LIKE '%' || u.password || '%'""", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM bitacora
                WHERE COALESCE(datos_nuevos::TEXT, '') || COALESCE(datos_anteriores::TEXT, '') LIKE ?""",
                Integer.class, "%" + hashNuevo + "%")).isZero();
    }
}
