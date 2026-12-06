package com.creconf.backend.dto;

/**
 * Fase 3.9: un pendiente calculado en vivo (no se guarda): cuantos hay, que dice y a que pantalla lleva.
 * clave identifica el tipo (la pantalla elige el icono con ella); ruta es la ruta de la pantalla con sus
 * parametros (p. ej. "despachos?vista=SIN_RECOGER"); urgente = algo ya vencido o atrasado.
 */
public record Recordatorio(String clave, String titulo, String detalle, long cantidad, String ruta, boolean urgente) {

    // claves
    public static final String PAGOS_QR = "PAGOS_QR";
    public static final String MUESTRAS = "MUESTRAS";
    public static final String LISTAS = "LISTAS";
    /** V28: prospectos con el diseño aprobado que falta confirmar como pedido. */
    public static final String PROSPECTOS = "PROSPECTOS";
    public static final String DISENOS = "DISENOS";
    public static final String TALLAJES = "TALLAJES";
    public static final String SIN_RECOGER = "SIN_RECOGER";
    public static final String POR_PROGRAMAR = "POR_PROGRAMAR";
    public static final String ENTREGA_RETRASO = "ENTREGA_RETRASO";
    public static final String ENTREGAS_SEMANA = "ENTREGAS_SEMANA";
    public static final String CUMPLEANOS = "CUMPLEANOS";
    public static final String ESTANCADOS = "ESTANCADOS";
    public static final String ATRASADOS = "ATRASADOS";
    public static final String META_AREA = "META_AREA";
    public static final String LISTOS_ATC = "LISTOS_ATC";
    public static final String REPOSICIONES = "REPOSICIONES";
    public static final String INSUMOS = "INSUMOS";

    /** La ruta sin parametros ("despachos?vista=X" → "despachos"), para ver si el usuario puede abrirla. */
    public String pantalla() {
        int i = ruta.indexOf('?');
        return i < 0 ? ruta : ruta.substring(0, i);
    }
}
