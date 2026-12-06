package com.creconf.backend.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.OffsetDateTime;

/**
 * Archivo subido (V18): comprobantes de pago y, mas adelante, pautas, muestras y listas.
 * Aqui solo van los datos; el contenido esta en la carpeta local o en Supabase Storage
 * (ver ArchivoService), bajo {@link #clave}.
 */
@Entity
@Table(name = "archivo")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class Archivo {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_archivo")
    @EqualsAndHashCode.Include
    private Integer idArchivo;

    @Column(name = "clave", nullable = false, unique = true, length = 300)
    private String clave;

    /** "local" o "supabase": donde quedo guardado. */
    @Column(name = "proveedor", nullable = false, length = 20)
    private String proveedor;

    @Column(name = "nombre_original", length = 200)
    private String nombreOriginal;

    @Column(name = "tipo_mime", nullable = false, length = 100)
    private String tipoMime;

    @Column(name = "tamano_bytes", nullable = false)
    private Long tamanoBytes;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "subido_por")
    private Usuario subidoPor;

    @Column(name = "fecha_subida", nullable = false, insertable = false, updatable = false)
    @org.hibernate.annotations.Generated
    private OffsetDateTime fechaSubida;
}
