package com.creconf.backend.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.OffsetDateTime;

/**
 * Enlace de un solo uso para crear o restablecer la contraseña (V15).
 * Solo se guarda el hash SHA-256 del token: el token real viaja unicamente
 * en el correo.
 */
@Entity
@Table(name = "token_restablecimiento")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
@ToString(exclude = {"tokenHash", "usuario"})
public class TokenRestablecimiento {

    public static final String RECUPERACION = "RECUPERACION";
    public static final String INVITACION = "INVITACION";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_token")
    @EqualsAndHashCode.Include
    private Long idToken;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_usuario", nullable = false)
    private Usuario usuario;

    /** SHA-256 del token en hexadecimal (64 caracteres). Nunca el token. */
    @Column(name = "token_hash", nullable = false, length = 64, updatable = false)
    private String tokenHash;

    /** RECUPERACION (lo pidio la persona) o INVITACION (lo envio el administrador). */
    @Column(name = "tipo", nullable = false, length = 20, updatable = false)
    private String tipo;

    @Column(name = "fecha_creacion", nullable = false, updatable = false)
    private OffsetDateTime fechaCreacion;

    @Column(name = "fecha_vencimiento", nullable = false, updatable = false)
    private OffsetDateTime fechaVencimiento;

    /** null = sin usar. Con fecha, el enlace ya no sirve. */
    @Column(name = "fecha_uso")
    private OffsetDateTime fechaUso;

    public boolean sirve(OffsetDateTime ahora) {
        return fechaUso == null && fechaVencimiento.isAfter(ahora);
    }
}
