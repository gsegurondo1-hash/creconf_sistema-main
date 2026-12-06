package com.creconf.backend.entity;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "cliente")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class Cliente {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_cliente")
    @EqualsAndHashCode.Include
    private Integer idCliente;

    /** Opcional (V11): los clientes no inician sesion. Se reserva para un posible portal. */
    @OneToOne(fetch = FetchType.LAZY, optional = true)
    @JoinColumn(name = "id_usuario", nullable = true, unique = true)
    private Usuario usuario;

    @Column(name = "nombre", nullable = false, length = 150)
    private String nombre;

    @Column(name = "telefono", length = 30)
    private String telefono;

    @Column(name = "nro_documento", nullable = false, unique = true, length = 30)
    private String nroDocumento;

    @Column(name = "ciudad", nullable = false, length = 50)
    private String ciudad;

    @Column(name = "habilitado", nullable = false)
    @Builder.Default
    private Boolean habilitado = true;

    /** V17: cumpleaños (opcional). */
    @Column(name = "fecha_nacimiento")
    private java.time.LocalDate fechaNacimiento;

    /** V17 "Cliente desde": la pone la base al crear (DEFAULT now()); un trigger la deja de solo lectura. */
    @Column(name = "fecha_registro", insertable = false, updatable = false)
    @org.hibernate.annotations.Generated
    private java.time.OffsetDateTime fechaRegistro;

    /** V17: quien lo registro (de la sesion). Vacio en clientes anteriores a V17 si la bitacora no lo sabia. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "registrado_por", updatable = false)
    private Usuario registradoPor;

    /** V20: club aliado del cliente; su descuento se aplica solo en sus proformas. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_alianza")
    private Alianza alianza;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "alianza_asignada_por")
    private Usuario alianzaAsignadaPor;

    @Column(name = "alianza_asignada_en")
    private java.time.OffsetDateTime alianzaAsignadaEn;
}
