package com.creconf.backend.repository;

import com.creconf.backend.entity.Cliente;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import java.util.Optional;

public interface ClienteRepository extends JpaRepository<Cliente, Integer>, JpaSpecificationExecutor<Cliente> {

    Optional<Cliente> findByNroDocumento(String nroDocumento);

    boolean existsByNroDocumento(String nroDocumento);

    /** V28: mismo documento aunque se haya escrito con espacios, puntos, guiones o minusculas. */
    @org.springframework.data.jpa.repository.Query(value = """
            SELECT EXISTS (SELECT 1 FROM cliente
                           WHERE regexp_replace(upper(nro_documento), '[[:space:].-]', '', 'g') = :documento)""",
            nativeQuery = true)
    boolean existeDocumentoNormalizado(@org.springframework.data.repository.query.Param("documento") String documento);

    Page<Cliente> findByHabilitadoTrueAndNombreContainingIgnoreCase(String nombre, Pageable pageable);

    Page<Cliente> findByHabilitadoTrueAndCiudadIgnoreCase(String ciudad, Pageable pageable);

    Page<Cliente> findByHabilitadoTrue(Pageable pageable);

    /** V20: clientes que tienen esa alianza. */
    long countByAlianza_IdAlianza(Integer idAlianza);

    /** V17: habilitados que cumplen años en el mes, por dia y nombre. */
    @org.springframework.data.jpa.repository.Query("""
            SELECT c FROM Cliente c
            WHERE c.habilitado = true AND c.fechaNacimiento IS NOT NULL
              AND extract(month from c.fechaNacimiento) = :mes
            ORDER BY extract(day from c.fechaNacimiento), c.nombre""")
    java.util.List<Cliente> cumpleanerosDelMes(@org.springframework.data.repository.query.Param("mes") int mes);
}
