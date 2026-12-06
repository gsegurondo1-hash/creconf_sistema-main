package com.creconf.backend.entity;

import com.creconf.backend.dto.Usuarios;
import jakarta.persistence.*;
import lombok.*;
import java.time.OffsetDateTime;

@Entity
@Table(name = "usuario")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
@ToString(exclude = {"password"})
public class Usuario {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_usuario")
    @EqualsAndHashCode.Include
    private Integer idUsuario;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_rol", nullable = false)
    private Rol rol;

    /** Nombre para iniciar sesion (V12). Unico sin distinguir mayusculas; se guarda en minusculas. */
    @Column(name = "username", nullable = false, length = 30)
    private String username;

    @Column(name = "nombre", nullable = false, length = 150)
    private String nombre;

    @Column(name = "telefono", length = 30)
    private String telefono;

    @Column(name = "email", nullable = false, unique = true, length = 100)
    private String email;

    /** Hash BCrypt (nunca texto plano). Se genera con PasswordEncoder en el Service. */
    @Column(name = "password", nullable = false, length = 255)
    private String password;

    @Column(name = "direccion", columnDefinition = "TEXT")
    private String direccion;

    @Column(name = "fecha_registro", nullable = false, updatable = false)
    private OffsetDateTime fechaRegistro;

    @Column(name = "habilitado", nullable = false)
    @Builder.Default
    private Boolean habilitado = true;

    /** Intentos de login fallidos seguidos (V14). Vuelve a 0 con un login correcto. */
    @Column(name = "intentos_fallidos", nullable = false)
    @Builder.Default
    private Integer intentosFallidos = 0;

    /** Mientras este en el futuro, la cuenta no puede entrar. El bloqueo vence solo. */
    @Column(name = "bloqueado_hasta")
    private OffsetDateTime bloqueadoHasta;

    @Column(name = "ultimo_acceso")
    private OffsetDateTime ultimoAcceso;

    /** V28: verificacion en dos pasos (codigo de 6 digitos de una app del celular). */
    @Column(name = "mfa_activo", nullable = false)
    @Builder.Default
    private Boolean mfaActivo = false;

    /** V28: secreto TOTP cifrado con AES-GCM (nunca en texto plano ni en la bitacora). */
    @Column(name = "mfa_secreto", columnDefinition = "TEXT")
    private String mfaSecreto;

    /** V28: paso de 30 s del ultimo codigo aceptado (el mismo codigo no sirve dos veces). */
    @Column(name = "mfa_ultimo_paso")
    private Long mfaUltimoPaso;

    /** V16: tema de la interfaz (claro u oscuro). Se aplica al iniciar sesion. */
    @Convert(converter = com.creconf.backend.entity.converter.TemaVisualConverter.class)
    @Column(name = "tema_preferido", nullable = false, length = 10)
    @Builder.Default
    private TemaVisual temaPreferido = TemaVisual.CLARO;

    @PrePersist
    void prePersist() {
        if (fechaRegistro == null) {
            fechaRegistro = OffsetDateTime.now();
        }
        normalizarCorreo();
    }

    @PreUpdate
    void preUpdate() {
        normalizarCorreo();
    }

    /** V13: el correo siempre se guarda sin espacios y en minusculas. */
    private void normalizarCorreo() {
        email = Usuarios.normalizarCorreo(email);
    }
}
