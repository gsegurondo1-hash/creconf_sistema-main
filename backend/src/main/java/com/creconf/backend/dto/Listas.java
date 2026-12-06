package com.creconf.backend.dto;

import com.creconf.backend.entity.EstadoPedido;
import com.creconf.backend.entity.MoldeLista;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/** Lista confirmada de un pedido (V22): resumen por molde, talla y tipo de prenda, con versiones. */
public final class Listas {

    private Listas() {
    }

    public record TipoPrenda(Integer idTipoPrenda, String nombre) {
    }

    /** V23: talla del catalogo de un molde. usos = en cuantas listas se uso (si es 0 se puede eliminar). */
    public record Talla(Integer idTalla, MoldeLista molde, String nombre, int orden, boolean habilitada, long usos) {
    }

    /** Una celda con cantidad: tipo de prenda x molde x talla. */
    public record Celda(MoldeLista molde, String talla, Integer idTipoPrenda, int cantidad) {
    }

    /** Observacion de una talla ("2 con manga larga"). */
    public record Observacion(MoldeLista molde, String talla, String texto) {
    }

    /** Lo que se guarda al confirmar (o corregir) la lista. Las celdas en 0 se ignoran. */
    public record Confirmar(Integer idPedido, String tela, String modelo, String observacionGeneral, String motivoCambio,
                            List<Celda> celdas, List<Observacion> observaciones) {
    }

    /** Una version de la lista, completa. */
    public record Lista(Integer idLista, Integer idPedido, String nroHoja, String nroHojaTrabajo, int version,
                        String coordinador, OffsetDateTime fecha, String tela, String modelo, String observacionGeneral,
                        String motivoCambio, int totalUnidades, Integer idArchivoRespaldo, String nombreRespaldo,
                        List<Celda> celdas, List<Observacion> observaciones, List<TipoPrenda> tipos,
                        java.util.Map<MoldeLista, List<String>> tallas) {

        /** Tallas del molde en el orden del catalogo (con las que use esta version aunque ya no esten). */
        public List<String> tallasDe(MoldeLista molde) {
            return tallas.getOrDefault(molde, List.of());
        }

        public int cantidad(MoldeLista molde, String talla, Integer idTipoPrenda) {
            return celdas.stream().filter(c -> c.molde() == molde && c.talla().equals(talla) && c.idTipoPrenda().equals(idTipoPrenda))
                    .mapToInt(Celda::cantidad).sum();
        }

        public int totalMolde(MoldeLista molde) {
            return celdas.stream().filter(c -> c.molde() == molde).mapToInt(Celda::cantidad).sum();
        }

        public String observacion(MoldeLista molde, String talla) {
            return observaciones.stream().filter(o -> o.molde() == molde && o.talla().equals(talla))
                    .map(Observacion::texto).findFirst().orElse(null);
        }
    }

    /** Fila del historial de versiones. */
    public record Version(Integer idLista, int version, String coordinador, OffsetDateTime fecha, int totalUnidades,
                          String motivoCambio) {
    }

    /** Pedido para la bandeja del coordinador. versionVigente = 0 si aun no tiene lista. */
    public record PedidoLista(Integer idPedido, String nroHoja, String nroHojaTrabajo, String cliente, String linea,
                              String asesor, int prendas, LocalDate fechaEntrega, EstadoPedido estado, int versionVigente,
                              OffsetDateTime fechaLista, String modeloSugerido) {
    }

    /** Fila del reporte: unidades de un tipo de prenda en una talla de un molde. */
    public record Unidades(MoldeLista molde, String talla, String tipoPrenda, long unidades) {
    }

    public record Reporte(List<Unidades> filas, long pedidos, java.util.Map<MoldeLista, List<String>> tallas) {

        public List<String> tallasDe(MoldeLista molde) {
            return tallas.getOrDefault(molde, List.of());
        }

        public long total() {
            return filas.stream().mapToLong(Unidades::unidades).sum();
        }
    }
}
