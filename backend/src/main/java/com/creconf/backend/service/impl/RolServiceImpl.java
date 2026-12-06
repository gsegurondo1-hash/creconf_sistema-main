package com.creconf.backend.service.impl;

import com.creconf.backend.entity.Rol;
import com.creconf.backend.exception.RecursoNoEncontradoException;
import com.creconf.backend.repository.RolRepository;
import com.creconf.backend.service.RolService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RolServiceImpl implements RolService {

    private final RolRepository rolRepository;

    @Override
    public List<Rol> listarHabilitados() {
        return rolRepository.findByHabilitadoTrue();
    }

    @Override
    public Rol buscarPorId(Integer idRol) {
        return rolRepository.findById(idRol)
                .orElseThrow(() -> new RecursoNoEncontradoException("Rol no encontrado: " + idRol));
    }

    @Override
    public Rol buscarPorNombre(String nombre) {
        return rolRepository.findByNombre(nombre)
                .orElseThrow(() -> new RecursoNoEncontradoException("Rol no encontrado: " + nombre));
    }
}
