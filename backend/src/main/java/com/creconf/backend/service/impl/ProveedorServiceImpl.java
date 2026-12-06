package com.creconf.backend.service.impl;

import com.creconf.backend.dto.ProveedorRequest;
import com.creconf.backend.entity.Proveedor;
import com.creconf.backend.exception.RecursoNoEncontradoException;
import com.creconf.backend.repository.ProveedorRepository;
import com.creconf.backend.service.ProveedorService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;
import org.springframework.transaction.annotation.Transactional;

@Service
@Validated
@RequiredArgsConstructor
@Transactional
public class ProveedorServiceImpl implements ProveedorService {

    private final ProveedorRepository proveedorRepository;

    @Override
    public Proveedor crear(ProveedorRequest request) {
        Proveedor proveedor = Proveedor.builder()
                .nombre(request.nombre())
                .contacto(request.contacto())
                .telefono(request.telefono())
                .email(request.email())
                .habilitado(true)
                .build();
        return proveedorRepository.save(proveedor);
    }

    @Override
    public Proveedor actualizar(Integer idProveedor, ProveedorRequest request) {
        Proveedor proveedor = obtener(idProveedor);
        proveedor.setNombre(request.nombre());
        proveedor.setContacto(request.contacto());
        proveedor.setTelefono(request.telefono());
        proveedor.setEmail(request.email());
        return proveedorRepository.save(proveedor);
    }

    @Override
    @Transactional(readOnly = true)
    public Proveedor buscarPorId(Integer idProveedor) {
        return obtener(idProveedor);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<Proveedor> listar(Pageable pageable) {
        return proveedorRepository.findByHabilitadoTrue(pageable);
    }

    @Override
    public void deshabilitar(Integer idProveedor) {
        Proveedor proveedor = obtener(idProveedor);
        proveedor.setHabilitado(false);
        proveedorRepository.save(proveedor);
    }

    private Proveedor obtener(Integer idProveedor) {
        return proveedorRepository.findById(idProveedor)
                .orElseThrow(() -> new RecursoNoEncontradoException("Proveedor no encontrado: " + idProveedor));
    }
}
