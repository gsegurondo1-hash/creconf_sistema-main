package com.creconf.backend.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Salida del taller (V25, planilla COD. 140503): muestra, tallaje prestado a un cliente u otra cosa
 * que sale y debe volver. El estado (fuera, vence hoy, vencido, devuelto) se calcula con la fecha.
 */
@Entity
@Table(name = "salida_taller")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class SalidaTaller {

    public static final String MUESTRA = "Muestra";
    public static final String TALLAJE = "Tallaje";
    public static final String OTRO = "Otro";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_salida")
    @EqualsAndHashCode.Include
    private Integer idSalida;

    @Column(name = "nro_salida", nullable = false, unique = true, length = 20)
    private String nroSalida;

    @Column(name = "tipo", nullable = false, length = 20)
    private String tipo;

    @Column(name = "fecha_salida", nullable = false)
    private OffsetDateTime fechaSalida;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_cliente")
    private Cliente cliente;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_asesor")
    private Empleado asesor;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_encargado", nullable = false)
    private Empleado encargado;

    @Column(name = "descripcion", columnDefinition = "TEXT")
    private String descripcion;

    @Column(name = "observacion", columnDefinition = "TEXT")
    private String observacion;

    @Column(name = "fecha_compromiso", nullable = false)
    private LocalDate fechaCompromiso;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_usuario_registra", nullable = false)
    private Usuario registra;

    @Column(name = "fecha_devolucion")
    private OffsetDateTime fechaDevolucion;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_empleado_recibe")
    private Empleado recibe;

    @Column(name = "devuelto_por", length = 150)
    private String devueltoPor;

    @Column(name = "observacion_devolucion", columnDefinition = "TEXT")
    private String observacionDevolucion;

    @OneToMany(mappedBy = "salida", cascade = CascadeType.PERSIST)
    @OrderBy("idDetalle")
    @Builder.Default
    private List<SalidaTallerDetalle> detalles = new ArrayList<>();
}
