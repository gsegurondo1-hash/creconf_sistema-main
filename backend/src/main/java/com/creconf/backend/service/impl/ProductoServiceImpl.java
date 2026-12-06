package com.creconf.backend.service.impl;

import com.creconf.backend.dto.ProductoRequest;
import com.creconf.backend.dto.ProductoResponse;
import com.creconf.backend.dto.Productos;
import com.creconf.backend.entity.Producto;
import com.creconf.backend.entity.TipoProducto;
import com.creconf.backend.entity.VarianteProducto;
import com.creconf.backend.exception.DuplicadoException;
import com.creconf.backend.exception.RecursoNoEncontradoException;
import com.creconf.backend.exception.ReglaDeNegocioException;
import com.creconf.backend.repository.ProductoRepository;
import com.creconf.backend.repository.TipoProductoRepository;
import com.creconf.backend.repository.VarianteProductoRepository;
import com.creconf.backend.service.ProductoService;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
@Validated
@RequiredArgsConstructor
@Transactional
public class ProductoServiceImpl implements ProductoService {

    private final ProductoRepository productoRepository;
    private final TipoProductoRepository tipoProductoRepository;
    private final VarianteProductoRepository varianteProductoRepository;

    @Override
    public ProductoResponse crear(ProductoRequest request) {
        TipoProducto tipo = tipo(request.idTipoProducto());
        String codigo = codigo(request.codigo());
        validar(request, codigo, null);

        Producto producto = Producto.builder()
                .tipoProducto(tipo)
                .nombre(request.nombre().trim())
                .linea(StringUtils.hasText(request.linea()) ? request.linea() : null)
                .descripcion(limpiar(request.descripcion()))
                .precioBase(request.precioBase())
                .moneda(request.moneda() != null ? request.moneda() : "BOB")
                .marca(request.marca())
                .codigo(codigo)
                .venta(request.venta())
                .coleccion(limpiar(request.coleccion()))
                .habilitado(true)
                .build();

        return toResponse(productoRepository.save(producto));
    }

    @Override
    public ProductoResponse actualizar(Integer idProducto, ProductoRequest request) {
        Producto producto = obtener(idProducto);
        String codigo = codigo(request.codigo());
        validar(request, codigo, idProducto);
        if (!producto.getTipoProducto().getIdTipoProducto().equals(request.idTipoProducto())) {
            producto.setTipoProducto(tipo(request.idTipoProducto()));
        }
        // al bajar el precio base, ninguna talla puede quedar con precio negativo
        for (VarianteProducto v : varianteProductoRepository.findByProducto_IdProductoAndHabilitadoTrue(idProducto)) {
            if (request.precioBase().add(v.getSobreprecio()).signum() < 0) {
                throw new ReglaDeNegocioException("Con precio base " + request.precioBase() + " Bs la talla " + v.getTalla()
                        + " quedaría con precio negativo (ajuste " + v.getSobreprecio() + " Bs). Corrige primero su precio.");
            }
        }
        producto.setNombre(request.nombre().trim());
        producto.setLinea(StringUtils.hasText(request.linea()) ? request.linea() : null);
        producto.setDescripcion(limpiar(request.descripcion()));
        producto.setPrecioBase(request.precioBase());
        producto.setMarca(request.marca());
        producto.setCodigo(codigo);
        producto.setVenta(request.venta());
        producto.setColeccion(limpiar(request.coleccion()));
        if (request.moneda() != null) producto.setMoneda(request.moneda());
        return toResponse(productoRepository.save(producto));
    }

    @Override
    @Transactional(readOnly = true)
    public ProductoResponse buscarPorId(Integer idProducto) {
        return toResponse(obtener(idProducto));
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ProductoResponse> listar(Pageable pageable) {
        return productoRepository.findByHabilitadoTrue(pageable).map(this::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ProductoResponse> listarPorLinea(String linea, Pageable pageable) {
        return productoRepository.findByHabilitadoTrueAndLinea(linea, pageable).map(this::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ProductoResponse> buscarPorNombre(String nombre, Pageable pageable) {
        return productoRepository.findByHabilitadoTrueAndNombreContainingIgnoreCase(nombre, pageable)
                .map(this::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ProductoResponse> buscar(String texto, String marca, Pageable pageable) {
        Specification<Producto> filtro = (raiz, consulta, cb) -> {
            List<Predicate> c = new ArrayList<>();
            c.add(cb.isTrue(raiz.get("habilitado")));
            if (StringUtils.hasText(marca)) {
                c.add(cb.equal(raiz.get("marca"), marca));
            }
            if (StringUtils.hasText(texto)) {
                String patron = "%" + texto.trim().toLowerCase(Locale.ROOT) + "%";
                c.add(cb.or(cb.like(cb.lower(raiz.get("nombre")), patron),
                        cb.like(cb.lower(cb.coalesce(raiz.get("codigo"), "")), patron),
                        cb.like(cb.lower(cb.coalesce(raiz.get("coleccion"), "")), patron)));
            }
            return cb.and(c.toArray(Predicate[]::new));
        };
        Pageable orden = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), Sort.by("marca", "nombre"));
        return productoRepository.findAll(filtro, orden).map(this::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Productos.PrecioTalla> preciosPorTalla(Integer idProducto) {
        Producto p = obtener(idProducto);
        Map<String, List<VarianteProducto>> porTalla = new LinkedHashMap<>();
        for (VarianteProducto v : varianteProductoRepository.findByProducto_IdProductoAndHabilitadoTrue(idProducto)) {
            porTalla.computeIfAbsent(v.getTalla(), t -> new ArrayList<>()).add(v);
        }
        List<Productos.PrecioTalla> precios = new ArrayList<>();
        porTalla.forEach((talla, vs) -> {
            BigDecimal ajuste = vs.get(0).getSobreprecio();
            boolean distintos = vs.stream().anyMatch(v -> v.getSobreprecio().compareTo(ajuste) != 0);
            precios.add(new Productos.PrecioTalla(talla, p.getPrecioBase().add(ajuste), ajuste, vs.size(), distintos));
        });
        return precios;
    }

    @Override
    public void fijarPrecioTalla(Integer idProducto, String talla, BigDecimal precio) {
        Producto p = obtener(idProducto);
        if (precio == null || precio.signum() < 0) {
            throw new ReglaDeNegocioException("El precio de la talla no puede ser negativo");
        }
        List<VarianteProducto> deLaTalla = varianteProductoRepository.findByProducto_IdProductoAndHabilitadoTrue(idProducto)
                .stream().filter(v -> v.getTalla().equalsIgnoreCase(talla == null ? "" : talla.trim())).toList();
        if (deLaTalla.isEmpty()) {
            throw new RecursoNoEncontradoException("El producto «" + p.getNombre() + "» no tiene la talla " + talla);
        }
        BigDecimal ajuste = precio.setScale(2, RoundingMode.HALF_UP).subtract(p.getPrecioBase());
        deLaTalla.forEach(v -> v.setSobreprecio(ajuste));
        varianteProductoRepository.saveAll(deLaTalla);
    }

    @Override
    public void deshabilitar(Integer idProducto) {
        Producto producto = obtener(idProducto);
        producto.setHabilitado(false);
        productoRepository.save(producto);
    }

    // ------------------------------------------------------------------

    private void validar(ProductoRequest r, String codigo, Integer idActual) {
        if (Producto.VENTA_POR_UNIDAD.equals(r.venta()) && !Producto.MARCA_STRIVO.equals(r.marca())) {
            throw new ReglaDeNegocioException("Solo las prendas STRIVO se venden por unidad (las de CRECONF se hacen a pedido)");
        }
        if (codigo != null) {
            productoRepository.findByCodigoIgnoreCase(codigo)
                    .filter(otro -> !otro.getIdProducto().equals(idActual))
                    .ifPresent(otro -> {
                        throw new DuplicadoException("El código " + codigo + " ya es de «" + otro.getNombre() + "»");
                    });
        }
    }

    private TipoProducto tipo(Integer idTipo) {
        return tipoProductoRepository.findById(idTipo)
                .orElseThrow(() -> new RecursoNoEncontradoException("Tipo de producto no encontrado: " + idTipo));
    }

    private Producto obtener(Integer idProducto) {
        return productoRepository.findById(idProducto)
                .orElseThrow(() -> new RecursoNoEncontradoException("Producto no encontrado: " + idProducto));
    }

    private static String codigo(String codigo) {
        return StringUtils.hasText(codigo) ? codigo.trim().toUpperCase(Locale.ROOT) : null;
    }

    private static String limpiar(String texto) {
        return StringUtils.hasText(texto) ? texto.trim() : null;
    }

    private ProductoResponse toResponse(Producto p) {
        return new ProductoResponse(
                p.getIdProducto(), p.getTipoProducto().getIdTipoProducto(), p.getTipoProducto().getNombre(),
                p.getNombre(), p.getLinea(), p.getDescripcion(), p.getPrecioBase(), p.getMoneda(), p.getHabilitado(),
                p.getMarca(), p.getCodigo(), p.getVenta(), p.getColeccion()
        );
    }
}
