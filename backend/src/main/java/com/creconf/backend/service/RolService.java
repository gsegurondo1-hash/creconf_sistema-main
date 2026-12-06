package com.creconf.backend.service;

import com.creconf.backend.entity.Rol;
import java.util.List;

public interface RolService {
    List<Rol> listarHabilitados();
    Rol buscarPorId(Integer idRol);
    Rol buscarPorNombre(String nombre);
}
