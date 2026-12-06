package com.creconf.backend.service.impl;

import com.creconf.backend.entity.Bitacora;
import com.creconf.backend.entity.Usuario;
import com.creconf.backend.exception.RecursoNoEncontradoException;
import com.creconf.backend.repository.BitacoraRepository;
import com.creconf.backend.repository.UsuarioRepository;
import com.creconf.backend.service.BitacoraService;
import lombok.RequiredArgsConstructor;
import com.creconf.backend.config.TiempoConfig;
import com.creconf.backend.dto.BitacoraResponse;
import com.creconf.backend.exception.ReglaDeNegocioException;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Para pedido/cliente/insumo/usuario, la bitacora se llena SOLA via
 * trigger de BD (ver V2__funciones_y_triggers.sql). Este service es
 * para el resto de tablas del Ciclo 1 (tipo_producto, producto,
 * variante_producto, proveedor) que no tienen trigger, y para dejar
 * trazabilidad de acciones que no son solo INSERT/UPDATE/DELETE.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class BitacoraServiceImpl implements BitacoraService {

    private final BitacoraRepository bitacoraRepository;
    private final UsuarioRepository usuarioRepository;

    @Override
    public void registrar(Integer idUsuario, String tablaAfectada, Integer registroAfectado,
                           String accion, Map<String, Object> datosAnteriores, Map<String, Object> datosNuevos) {
        // V28: sin autor cuando lo hace el sistema (por ejemplo, una prueba o una carga de datos)
        Usuario usuario = idUsuario == null ? null : usuarioRepository.findById(idUsuario)
                .orElseThrow(() -> new RecursoNoEncontradoException("Usuario no encontrado: " + idUsuario));

        Bitacora bitacora = Bitacora.builder()
                .usuario(usuario)
                .tablaAfectada(tablaAfectada)
                .registroAfectado(registroAfectado)
                .accion(accion)
                .datosAnteriores(datosAnteriores)
                .datosNuevos(datosNuevos)
                .build();
        bitacoraRepository.save(bitacora);
    }

    @Override
    public void registrarSeguridad(Integer idUsuarioActor, Integer idUsuarioAfectado, String mensaje,
                                   Map<String, Object> detalle) {
        Map<String, Object> datos = new LinkedHashMap<>();
        datos.put("mensaje", mensaje);
        if (detalle != null) {
            datos.putAll(detalle);
        }
        bitacoraRepository.save(Bitacora.builder()
                .usuario(idUsuarioActor == null ? null : usuarioRepository.getReferenceById(idUsuarioActor))
                .tablaAfectada("usuario")
                .registroAfectado(idUsuarioAfectado == null ? 0 : idUsuarioAfectado)
                .accion(ACCION_SEGURIDAD)
                .datosNuevos(datos)
                .build());
    }

    @Override
    @Transactional(readOnly = true)
    public Page<Bitacora> consultarPorRegistro(String tablaAfectada, Integer registroAfectado, Pageable pageable) {
        return bitacoraRepository.findByTablaAfectadaAndRegistroAfectadoOrderByFechaEventoDesc(
                tablaAfectada, registroAfectado, pageable);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<Bitacora> consultarTodo(Pageable pageable) {
        return bitacoraRepository.findAllByOrderByFechaEventoDesc(pageable);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<BitacoraResponse> buscar(String tabla, String accion, Integer idUsuario,
                                         LocalDate desde, LocalDate hasta, Pageable pageable) {
        if (desde != null && hasta != null && hasta.isBefore(desde)) {
            throw new ReglaDeNegocioException("El rango de fechas esta al reves");
        }
        Specification<Bitacora> filtro = (raiz, consulta, cb) -> {
            List<Predicate> condiciones = new ArrayList<>();
            if (tabla != null && !tabla.isBlank()) {
                condiciones.add(cb.equal(raiz.get("tablaAfectada"), tabla));
            }
            if (accion != null && !accion.isBlank()) {
                condiciones.add(cb.equal(raiz.get("accion"), accion));
            }
            if (idUsuario != null) {
                condiciones.add(cb.equal(raiz.get("usuario").get("idUsuario"), idUsuario));
            }
            if (desde != null) {
                condiciones.add(cb.greaterThanOrEqualTo(raiz.get("fechaEvento"),
                        desde.atStartOfDay(TiempoConfig.ZONA_BOLIVIA).toOffsetDateTime()));
            }
            if (hasta != null) {
                condiciones.add(cb.lessThan(raiz.get("fechaEvento"),
                        hasta.plusDays(1).atStartOfDay(TiempoConfig.ZONA_BOLIVIA).toOffsetDateTime()));
            }
            return cb.and(condiciones.toArray(Predicate[]::new));
        };
        Pageable masRecientePrimero = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                Sort.by(Sort.Direction.DESC, "fechaEvento", "idBitacora"));
        return bitacoraRepository.findAll(filtro, masRecientePrimero).map(b -> new BitacoraResponse(
                b.getIdBitacora(), b.getFechaEvento(), b.getUsuario() == null ? null : b.getUsuario().getNombre(),
                b.getTablaAfectada(), b.getRegistroAfectado(), b.getAccion(), b.getDatosAnteriores(), b.getDatosNuevos()));
    }

    @Override
    @Transactional(readOnly = true)
    public List<String> tablas() {
        return bitacoraRepository.tablasConEventos();
    }
}
