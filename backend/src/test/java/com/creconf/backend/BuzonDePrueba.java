package com.creconf.backend;

import com.creconf.backend.service.CorreoService;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Correo de las pruebas de integracion: no envia nada, guarda los mensajes
 * para que la prueba los revise (y saque el token del enlace). Reemplaza al
 * CorreoService real por ser @Primary. Vaciarlo antes de cada prueba.
 */
@Component
@Primary
public class BuzonDePrueba implements CorreoService {

    public record Mensaje(String para, String asunto, String texto, String html) {

        /** El token que viaja en el enlace del correo. */
        public String token() {
            Matcher m = Pattern.compile("token=([A-Za-z0-9_-]+)").matcher(texto);
            if (!m.find()) {
                throw new IllegalStateException("El correo no trae enlace con token");
            }
            return m.group(1);
        }
    }

    private final List<Mensaje> mensajes = new CopyOnWriteArrayList<>();
    private volatile boolean fallar;

    @Override
    public void enviar(String para, String asunto, String texto, String html) {
        if (fallar) {
            throw new IllegalStateException("Servidor de correo caido (simulado)");
        }
        mensajes.add(new Mensaje(para, asunto, texto, html));
    }

    public List<Mensaje> mensajes() {
        return List.copyOf(mensajes);
    }

    public Mensaje ultimo() {
        return mensajes.get(mensajes.size() - 1);
    }

    /** Simula que el servidor de correo no responde. */
    public void fallar(boolean fallar) {
        this.fallar = fallar;
    }

    public void vaciar() {
        mensajes.clear();
        fallar = false;
    }
}
