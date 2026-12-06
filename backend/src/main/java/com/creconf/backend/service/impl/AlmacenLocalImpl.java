package com.creconf.backend.service.impl;

import com.creconf.backend.config.ArchivosProperties;
import com.creconf.backend.service.AlmacenArchivos;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Archivos en una carpeta del equipo (desarrollo). La carpeta esta en .gitignore. */
@Component
@ConditionalOnProperty(name = "creconf.archivos.proveedor", havingValue = "local", matchIfMissing = true)
public class AlmacenLocalImpl implements AlmacenArchivos {

    private final Path raiz;

    public AlmacenLocalImpl(ArchivosProperties propiedades) {
        this.raiz = Path.of(propiedades.getCarpeta()).toAbsolutePath().normalize();
    }

    @Override
    public String proveedor() {
        return "local";
    }

    @Override
    public void guardar(String clave, String tipoMime, byte[] datos) {
        Path destino = ruta(clave);
        try {
            Files.createDirectories(destino.getParent());
            Files.write(destino, datos);
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo guardar el archivo " + clave, e);
        }
    }

    @Override
    public byte[] leer(String clave) {
        try {
            return Files.readAllBytes(ruta(clave));
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo leer el archivo " + clave, e);
        }
    }

    @Override
    public void eliminar(String clave) {
        try {
            Files.deleteIfExists(ruta(clave));
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo borrar el archivo " + clave, e);
        }
    }

    /** La clave nunca puede salir de la carpeta (nada de ".."). */
    private Path ruta(String clave) {
        Path p = raiz.resolve(clave).normalize();
        if (!p.startsWith(raiz)) {
            throw new IllegalArgumentException("Clave de archivo invalida");
        }
        return p;
    }
}
