package com.creconf.backend.service.impl;

import com.creconf.backend.dto.InsumoRequest;
import com.creconf.backend.dto.InsumoResponse;
import com.creconf.backend.entity.Insumo;
import com.creconf.backend.exception.DuplicadoException;
import com.creconf.backend.exception.RecursoNoEncontradoException;
import com.creconf.backend.repository.InsumoRepository;
import com.creconf.backend.service.InsumoService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;
import org.springframework.transaction.annotation.Transactional;
import java.time.OffsetDateTime;
import java.util.List;

@Service
@Validated
@RequiredArgsConstructor
@Transactional
public class InsumoServiceImpl implements InsumoService {

    private final InsumoRepository insumoRepository;

    @Override
    public InsumoResponse crear(InsumoRequest request) {
        if (insumoRepository.existsByCodigoSku(request.codigoSku())) {
            throw new DuplicadoException("Ya existe un insumo con el SKU " + request.codigoSku());
        }
        Insumo insumo = Insumo.builder()
                .codigoSku(request.codigoSku())
                .nombre(request.nombre())
                .categoria(request.categoria())
                .unidadMedida(request.unidadMedida())
                .stockInicial(request.stockInicial())
                .existenciasActuales(request.stockInicial())
                .stockMinimo(request.stockMinimo())
                .detalles(request.detalles())
                .ultimaActualizacion(OffsetDateTime.now())
                .build();
        return toResponse(insumoRepository.save(insumo));
    }

    @Override
    public InsumoResponse actualizarDatos(Integer idInsumo, InsumoRequest request) {
        Insumo insumo = obtener(idInsumo);
        insumo.setNombre(request.nombre());
        insumo.setCategoria(request.categoria());
        insumo.setUnidadMedida(request.unidadMedida());
        insumo.setStockMinimo(request.stockMinimo());
        insumo.setDetalles(request.detalles());
        // existenciasActuales NO se toca aqui a proposito: solo cambia por
        // movimientos de inventario (InventarioService, Ciclo 4).
        return toResponse(insumoRepository.save(insumo));
    }

    @Override
    @Transactional(readOnly = true)
    public InsumoResponse buscarPorId(Integer idInsumo) {
        return toResponse(obtener(idInsumo));
    }

    @Override
    @Transactional(readOnly = true)
    public Page<InsumoResponse> listar(Pageable pageable) {
        return insumoRepository.findAllByOrderByNombreAsc(pageable).map(this::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public List<InsumoResponse> listarConAlerta() {
        return insumoRepository.findConAlerta().stream().map(this::toResponse).toList();
    }

    private Insumo obtener(Integer idInsumo) {
        return insumoRepository.findById(idInsumo)
                .orElseThrow(() -> new RecursoNoEncontradoException("Insumo no encontrado: " + idInsumo));
    }

    private InsumoResponse toResponse(Insumo i) {
        return new InsumoResponse(
                i.getIdInsumo(), i.getCodigoSku(), i.getNombre(), i.getCategoria(), i.getUnidadMedida(),
                i.getExistenciasActuales(), i.getStockMinimo(), i.isStockBajo(), i.getUltimaActualizacion()
        );
    }
}
