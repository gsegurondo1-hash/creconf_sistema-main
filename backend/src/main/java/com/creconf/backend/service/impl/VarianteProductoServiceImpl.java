package com.creconf.backend.service.impl;

import com.creconf.backend.dto.VarianteProductoRequest;
import com.creconf.backend.entity.Producto;
import com.creconf.backend.entity.VarianteProducto;
import com.creconf.backend.exception.DuplicadoException;
import com.creconf.backend.exception.RecursoNoEncontradoException;
import com.creconf.backend.exception.ReglaDeNegocioException;
import com.creconf.backend.repository.ProductoRepository;
import com.creconf.backend.repository.VarianteProductoRepository;
import com.creconf.backend.service.VarianteProductoService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

@Service
@Validated
@RequiredArgsConstructor
@Transactional
public class VarianteProductoServiceImpl implements VarianteProductoService {

    private final VarianteProductoRepository varianteProductoRepository;
    private final ProductoRepository productoRepository;

    @Override
    public VarianteProducto crear(VarianteProductoRequest request) {
        Producto producto = productoRepository.findById(request.idProducto())
                .orElseThrow(() -> new RecursoNoEncontradoException("Producto no encontrado: " + request.idProducto()));

        varianteProductoRepository.findByProducto_IdProductoAndTallaAndColorBase(
                        request.idProducto(), request.talla(), request.colorBase())
                .ifPresent(v -> {
                    throw new DuplicadoException("Ya existe la variante " + request.talla() + "/"
                            + request.colorBase() + " para este producto");
                });

        if (producto.getPrecioBase().add(request.sobreprecio()).signum() < 0) {
            throw new ReglaDeNegocioException("El precio de la talla " + request.talla() + " no puede quedar negativo: el precio base es "
                    + producto.getPrecioBase() + " Bs y el ajuste " + request.sobreprecio() + " Bs");
        }

        VarianteProducto variante = VarianteProducto.builder()
                .producto(producto)
                .talla(request.talla())
                .colorBase(request.colorBase())
                .sobreprecio(request.sobreprecio())
                .habilitado(true)
                .build();

        return varianteProductoRepository.save(variante);
    }

    @Override
    @Transactional(readOnly = true)
    public List<VarianteProducto> listarPorProducto(Integer idProducto) {
        return varianteProductoRepository.findByProducto_IdProductoAndHabilitadoTrue(idProducto);
    }

    @Override
    public void deshabilitar(Integer idVariante) {
        VarianteProducto variante = varianteProductoRepository.findById(idVariante)
                .orElseThrow(() -> new RecursoNoEncontradoException("Variante no encontrada: " + idVariante));
        variante.setHabilitado(false);
        varianteProductoRepository.save(variante);
    }
}
