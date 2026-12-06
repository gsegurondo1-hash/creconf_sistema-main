package com.creconf.backend.service;

import jakarta.annotation.security.RolesAllowed;
import com.creconf.backend.seguridad.Roles;
import jakarta.validation.Valid;
import com.creconf.backend.dto.ProductoRequest;
import com.creconf.backend.dto.ProductoResponse;
import com.creconf.backend.dto.Productos;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.util.List;

public interface ProductoService {
    @RolesAllowed({Roles.ADMINISTRADOR})
    ProductoResponse crear(@Valid ProductoRequest request);
    @RolesAllowed({Roles.ADMINISTRADOR})
    ProductoResponse actualizar(Integer idProducto, @Valid ProductoRequest request);
    ProductoResponse buscarPorId(Integer idProducto);
    Page<ProductoResponse> listar(Pageable pageable);
    Page<ProductoResponse> listarPorLinea(String linea, Pageable pageable);
    Page<ProductoResponse> buscarPorNombre(String nombre, Pageable pageable);
    @RolesAllowed({Roles.ADMINISTRADOR})
    void deshabilitar(Integer idProducto);

    /** V19: texto en nombre o codigo y marca (null = todas). Habilitados, por marca y nombre. */
    Page<ProductoResponse> buscar(String texto, String marca, Pageable pageable);

    /** V19: precio de cada talla del producto (precio base + ajuste de la talla). */
    List<Productos.PrecioTalla> preciosPorTalla(Integer idProducto);

    /**
     * V19: fija el precio final de una talla (todos sus colores): el ajuste = precio - precio base,
     * que puede ser negativo (tallas de niño) o positivo (tallas especiales). Lo usa el Administrador.
     */
    @RolesAllowed({Roles.ADMINISTRADOR})
    void fijarPrecioTalla(Integer idProducto, String talla, BigDecimal precio);
}
