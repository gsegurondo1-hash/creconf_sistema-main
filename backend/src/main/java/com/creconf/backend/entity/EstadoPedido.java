package com.creconf.backend.entity;

/**
 * Corresponde al ENUM nativo de Postgres "estado_pedido_enum".
 * Los valores de BD tienen tildes/espacios ("Diseño Aprobado", "Listo
 * para Despacho"), que no son identificadores Java validos, por eso
 * cada constante guarda su valor real de BD en {@link #valorBd} y se
 * traduce con {@link com.creconf.backend.entity.converter.EstadoPedidoConverter}
 * en vez de depender de NAMED_ENUM (que compara por Enum.name()).
 *
 * Transiciones que SOLO deben ocurrir via trigger de BD (no se deben
 * forzar a mano desde el Service): DISENO_APROBADO -> EN_PRODUCCION
 * (trigger actualizar_estado_diseno), EN_PRODUCCION -> LISTO_PARA_DESPACHO
 * (trigger generar_stock_excedente al completar la ultima etapa) y
 * LISTO_PARA_DESPACHO -> ENTREGADO (trigger actualizar_estado_entrega).
 */
public enum EstadoPedido implements EnumBd {
    REGISTRADO("Registrado"),
    COORDINANDO_DISENO("Coordinando Diseño"),
    DISENO_APROBADO("Diseño Aprobado"),
    COORDINANDO_LISTA("Coordinando Lista"),
    EN_PRODUCCION("En Producción"),
    LISTO_PARA_DESPACHO("Listo para Despacho"),
    ENTREGADO("Entregado"),
    CANCELADO("Cancelado");

    private final String valorBd;

    EstadoPedido(String valorBd) {
        this.valorBd = valorBd;
    }

    @Override
    public String getValorBd() {
        return valorBd;
    }

    /**
     * Transiciones que un usuario puede hacer "a mano" (Asesor/Administrador).
     * Todas las demas las provoca otro modulo, para que el estado del pedido
     * siempre refleje algo que realmente paso:
     *   REGISTRADO          -> COORDINANDO_DISENO   al asignar diseñador (DisenoService)
     *   COORDINANDO_DISENO  -> DISENO_APROBADO      al aprobar el diseño (trigger de BD)
     *   COORDINANDO_LISTA   -> EN_PRODUCCION        al entrar a la primera area del taller (lista confirmada y 50% pagado; TallerService)
     *   EN_PRODUCCION       -> LISTO_PARA_DESPACHO  al bajar el pedido completo a ATC (TallerService; flujo anterior: 5 etapas, trigger)
     *   LISTO_PARA_DESPACHO -> ENTREGADO            al confirmar la entrega (Despacho, Ciclo 5)
     *
     * Solo se puede cancelar ANTES de producir: una vez cortada la tela,
     * cancelar ya no es un cambio de estado sino una perdida a gestionar.
     */
    public boolean puedePasarManualmenteA(EstadoPedido destino) {
        return switch (this) {
            case REGISTRADO, COORDINANDO_DISENO, COORDINANDO_LISTA -> destino == CANCELADO;
            case DISENO_APROBADO -> destino == COORDINANDO_LISTA || destino == CANCELADO;
            case EN_PRODUCCION, LISTO_PARA_DESPACHO, ENTREGADO, CANCELADO -> false;
        };
    }

    /** Explica al usuario como se llega a este estado cuando no es un cambio manual. */
    public String comoSeLlega() {
        return switch (this) {
            case COORDINANDO_DISENO -> "asignando un diseñador al pedido";
            case DISENO_APROBADO -> "aprobando el diseño";
            case COORDINANDO_LISTA -> "desde 'Diseño Aprobado'";
            case EN_PRODUCCION -> "entrando a la primera área del taller (requiere la lista confirmada y 50% pagado)";
            case LISTO_PARA_DESPACHO -> "bajando el pedido completo del taller a Atención al Cliente";
            case ENTREGADO -> "confirmando la entrega en Despacho";
            case REGISTRADO -> "solo al crear el pedido";
            case CANCELADO -> "cancelando antes de iniciar la produccion";
        };
    }

    /** true si el pedido ya no admite cambios (ni pagos nuevos, en el caso de CANCELADO). */
    public boolean esFinal() {
        return this == ENTREGADO || this == CANCELADO;
    }

    public static EstadoPedido desde(String valorBd) {
        return EnumBd.desde(EstadoPedido.class, valorBd);
    }
}
