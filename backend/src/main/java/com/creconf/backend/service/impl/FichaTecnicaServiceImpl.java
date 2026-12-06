package com.creconf.backend.service.impl;

import com.creconf.backend.dto.FichaTecnicaRequest;
import com.creconf.backend.dto.FichaTecnicaResponse;
import com.creconf.backend.entity.FichaTecnica;
import com.creconf.backend.entity.Insumo;
import com.creconf.backend.entity.Producto;
import com.creconf.backend.exception.RecursoNoEncontradoException;
import com.creconf.backend.repository.FichaTecnicaRepository;
import com.creconf.backend.repository.InsumoRepository;
import com.creconf.backend.repository.ProductoRepository;
import com.creconf.backend.service.FichaTecnicaService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

import static com.creconf.backend.service.impl.ReglasComunes.limpiar;

@Service
@Validated
@RequiredArgsConstructor
@Transactional
public class FichaTecnicaServiceImpl implements FichaTecnicaService {

    private final FichaTecnicaRepository fichaTecnicaRepository;
    private final ProductoRepository productoRepository;
    private final InsumoRepository insumoRepository;

    @Override
    public FichaTecnicaResponse definir(FichaTecnicaRequest request) {
        Producto producto = productoRepository.findById(request.idProducto())
                .orElseThrow(() -> new RecursoNoEncontradoException("Producto no encontrado: " + request.idProducto()));
        Insumo insumo = insumoRepository.findById(request.idInsumo())
                .orElseThrow(() -> new RecursoNoEncontradoException("Insumo no encontrado: " + request.idInsumo()));

        FichaTecnica f = fichaTecnicaRepository
                .findByProducto_IdProductoAndInsumo_IdInsumo(producto.getIdProducto(), insumo.getIdInsumo())
                .orElseGet(() -> FichaTecnica.builder().producto(producto).insumo(insumo).build());
        f.setCantidadEstimada(request.cantidadEstimada().setScale(4, RoundingMode.HALF_UP));
        f.setMermaPermitidaPorcentaje(request.mermaPermitidaPorcentaje() == null ? BigDecimal.ZERO
                : request.mermaPermitidaPorcentaje().setScale(2, RoundingMode.HALF_UP));
        f.setObservaciones(limpiar(request.observaciones()));
        return toResponse(fichaTecnicaRepository.saveAndFlush(f));
    }

    @Override
    public void quitar(Integer idFichaTecnica) {
        if (!fichaTecnicaRepository.existsById(idFichaTecnica)) {
            throw new RecursoNoEncontradoException("Linea de ficha tecnica no encontrada: " + idFichaTecnica);
        }
        fichaTecnicaRepository.deleteById(idFichaTecnica);
    }

    @Override
    @Transactional(readOnly = true)
    public List<FichaTecnicaResponse> listarPorProducto(Integer idProducto) {
        return fichaTecnicaRepository.findByProducto_IdProductoOrderByIdFichaTecnicaAsc(idProducto)
                .stream().map(this::toResponse).toList();
    }

    private FichaTecnicaResponse toResponse(FichaTecnica f) {
        Insumo i = f.getInsumo();
        return new FichaTecnicaResponse(f.getIdFichaTecnica(), f.getProducto().getIdProducto(), f.getProducto().getNombre(),
                i.getIdInsumo(), i.getCodigoSku(), i.getNombre(), i.getUnidadMedida(),
                f.getCantidadEstimada(), f.getMermaPermitidaPorcentaje(),
                f.getCantidadConMerma().setScale(4, RoundingMode.HALF_UP), f.getObservaciones());
    }
}
