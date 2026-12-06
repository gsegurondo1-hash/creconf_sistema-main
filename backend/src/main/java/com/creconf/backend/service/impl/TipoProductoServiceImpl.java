package com.creconf.backend.service.impl;

import com.creconf.backend.dto.TipoProductoRequest;
import com.creconf.backend.entity.TipoProducto;
import com.creconf.backend.exception.DuplicadoException;
import com.creconf.backend.exception.RecursoNoEncontradoException;
import com.creconf.backend.repository.TipoProductoRepository;
import com.creconf.backend.service.TipoProductoService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

@Service
@Validated
@RequiredArgsConstructor
@Transactional
public class TipoProductoServiceImpl implements TipoProductoService {

    private final TipoProductoRepository tipoProductoRepository;

    @Override
    public TipoProducto crear(TipoProductoRequest request) {
        if (tipoProductoRepository.findByNombre(request.nombre()).isPresent()) {
            throw new DuplicadoException("Ya existe un tipo de producto llamado " + request.nombre());
        }
        TipoProducto tipo = TipoProducto.builder()
                .nombre(request.nombre())
                .descripcion(request.descripcion())
                .dificultadProduccion(request.dificultadProduccion())
                .tiempoProduccionHoras(request.tiempoProduccionHoras())
                .habilitado(true)
                .build();
        return tipoProductoRepository.save(tipo);
    }

    @Override
    public TipoProducto actualizar(Integer idTipoProducto, TipoProductoRequest request) {
        TipoProducto tipo = obtener(idTipoProducto);
        tipo.setNombre(request.nombre());
        tipo.setDescripcion(request.descripcion());
        tipo.setDificultadProduccion(request.dificultadProduccion());
        tipo.setTiempoProduccionHoras(request.tiempoProduccionHoras());
        return tipoProductoRepository.save(tipo);
    }

    @Override
    @Transactional(readOnly = true)
    public TipoProducto buscarPorId(Integer idTipoProducto) {
        return obtener(idTipoProducto);
    }

    @Override
    @Transactional(readOnly = true)
    public List<TipoProducto> listarHabilitados() {
        return tipoProductoRepository.findByHabilitadoTrue();
    }

    @Override
    public void deshabilitar(Integer idTipoProducto) {
        TipoProducto tipo = obtener(idTipoProducto);
        tipo.setHabilitado(false);
        tipoProductoRepository.save(tipo);
    }

    private TipoProducto obtener(Integer idTipoProducto) {
        return tipoProductoRepository.findById(idTipoProducto)
                .orElseThrow(() -> new RecursoNoEncontradoException("Tipo de producto no encontrado: " + idTipoProducto));
    }
}
