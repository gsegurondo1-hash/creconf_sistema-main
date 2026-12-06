package com.creconf.backend.service.impl;

import com.creconf.backend.dto.EmpleadoRequest;
import com.creconf.backend.dto.EmpleadoResponse;
import com.creconf.backend.entity.Empleado;
import com.creconf.backend.entity.Usuario;
import com.creconf.backend.exception.RecursoNoEncontradoException;
import com.creconf.backend.repository.EmpleadoRepository;
import com.creconf.backend.service.EmpleadoService;
import com.creconf.backend.service.UsuarioService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

@Service
@Validated
@RequiredArgsConstructor
@Transactional
public class EmpleadoServiceImpl implements EmpleadoService {

    private final EmpleadoRepository empleadoRepository;
    private final UsuarioService usuarioService;

    @Override
    public EmpleadoResponse registrar(EmpleadoRequest request) {
        Usuario usuario = usuarioService.crear(
                request.idRol(), request.username(), request.nombre(), request.telefono(),
                request.email(), request.password(), null);

        Empleado empleado = Empleado.builder()
                .usuario(usuario)
                .tipoContrato(request.tipoContrato())
                .areaResponsable(request.areaResponsable())
                .habilitado(true)
                .build();

        return toResponse(empleadoRepository.save(empleado));
    }

    @Override
    @Transactional(readOnly = true)
    public EmpleadoResponse buscarPorId(Integer idEmpleado) {
        return toResponse(obtener(idEmpleado));
    }

    @Override
    @Transactional(readOnly = true)
    public List<EmpleadoResponse> listarPorArea(String areaResponsable) {
        return empleadoRepository.findByAreaResponsableAndHabilitadoTrue(areaResponsable)
                .stream().map(this::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<EmpleadoResponse> listarTodos() {
        return empleadoRepository.findByHabilitadoTrue().stream().map(this::toResponse).toList();
    }

    @Override
    public void deshabilitar(Integer idEmpleado) {
        Empleado empleado = obtener(idEmpleado);
        empleado.setHabilitado(false);
        empleadoRepository.save(empleado);
    }

    @Override
    public void habilitar(Integer idEmpleado) {
        Empleado empleado = obtener(idEmpleado);
        empleado.setHabilitado(true);
        empleadoRepository.save(empleado);
    }

    private Empleado obtener(Integer idEmpleado) {
        return empleadoRepository.findById(idEmpleado)
                .orElseThrow(() -> new RecursoNoEncontradoException("Empleado no encontrado: " + idEmpleado));
    }

    private EmpleadoResponse toResponse(Empleado e) {
        return new EmpleadoResponse(
                e.getIdEmpleado(), e.getUsuario().getIdUsuario(), e.getUsuario().getUsername(),
                e.getUsuario().getNombre(),
                e.getUsuario().getEmail(), e.getUsuario().getTelefono(),
                e.getTipoContrato(), e.getAreaResponsable(), e.getHabilitado()
        );
    }
}
