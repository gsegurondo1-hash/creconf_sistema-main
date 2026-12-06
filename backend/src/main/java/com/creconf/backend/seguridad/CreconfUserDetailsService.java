package com.creconf.backend.seguridad;

import com.creconf.backend.dto.Usuarios;
import com.creconf.backend.entity.Empleado;
import com.creconf.backend.entity.Usuario;
import com.creconf.backend.repository.EmpleadoRepository;
import com.creconf.backend.repository.UsuarioRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Login contra la tabla usuario, por CORREO (V13) sin distinguir
 * mayusculas: "Ventas@creconf.com" y "ventas@creconf.com" son la misma
 * cuenta. La contraseña si distingue mayusculas (la compara BCrypt).
 * El rol del usuario decide el menu y las pantallas.
 *
 * Mientras usuario.bloqueado_hasta este en el futuro la cuenta esta
 * bloqueada (demasiados intentos fallidos, V14) y no entra ni con la
 * contraseña correcta.
 *
 * La cuenta queda deshabilitada (Spring rechaza el login) si el usuario
 * esta deshabilitado o, cuando es empleado, si su empleado lo esta.
 * El rol Cliente no puede iniciar sesion: se trata como si el correo no
 * existiera (mismo mensaje, para no revelar nada).
 *
 * Vive en el backend (no en el frontend) para poder probar el login real
 * contra la base de pruebas (LoginIT).
 */
@Service
@RequiredArgsConstructor
public class CreconfUserDetailsService implements UserDetailsService {

    /** Mensaje unico para "no existe" y "contraseña mala": no revela que correos existen. */
    public static final String CREDENCIALES_INCORRECTAS = "Correo o contraseña incorrectos";

    private final UsuarioRepository usuarioRepository;
    private final EmpleadoRepository empleadoRepository;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public CuentaCreconf loadUserByUsername(String correo) throws UsernameNotFoundException {
        String buscado = Usuarios.normalizarCorreo(correo);
        Usuario usuario = (buscado == null || buscado.isEmpty() ? Optional.<Usuario>empty()
                : usuarioRepository.buscarPorCorreo(buscado))
                .filter(u -> AreaPorRol.puedeIniciarSesion(u.getRol().getNombre()))
                .orElseThrow(() -> new UsernameNotFoundException(CREDENCIALES_INCORRECTAS));

        Optional<Empleado> empleado = empleadoRepository.findByUsuario_IdUsuario(usuario.getIdUsuario());
        boolean habilitada = Boolean.TRUE.equals(usuario.getHabilitado())
                && empleado.map(e -> Boolean.TRUE.equals(e.getHabilitado())).orElse(true);

        // Bloqueada mientras bloqueado_hasta este en el futuro (V14); el bloqueo vence solo.
        boolean bloqueada = usuario.getBloqueadoHasta() != null
                && usuario.getBloqueadoHasta().isAfter(OffsetDateTime.now(clock));

        String rol = Roles.desdeNombreBd(usuario.getRol().getNombre());
        return new CuentaCreconf(
                usuario.getIdUsuario(),
                empleado.map(Empleado::getIdEmpleado).orElse(null),
                usuario.getEmail(),
                usuario.getPassword(),
                usuario.getNombre(),
                usuario.getRol().getNombre(),
                habilitada,
                bloqueada,
                List.of(new SimpleGrantedAuthority(Roles.autoridad(rol))));
    }
}
