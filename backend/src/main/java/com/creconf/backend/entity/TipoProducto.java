package com.creconf.backend.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "tipo_producto")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class TipoProducto {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_tipo_producto")
    @EqualsAndHashCode.Include
    private Integer idTipoProducto;

    @Column(name = "nombre", nullable = false, unique = true, length = 100)
    private String nombre;

    @Column(name = "descripcion", columnDefinition = "TEXT")
    private String descripcion;

    /** Mapea el ENUM nativo de Postgres "tipo_dificultad". */
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(name = "dificultad_produccion", nullable = false, columnDefinition = "tipo_dificultad")
    @Builder.Default
    private DificultadProduccion dificultadProduccion = DificultadProduccion.Media;

    @Column(name = "tiempo_produccion_horas", nullable = false)
    @Builder.Default
    private Integer tiempoProduccionHoras = 0;

    @Column(name = "habilitado", nullable = false)
    @Builder.Default
    private Boolean habilitado = true;
}
