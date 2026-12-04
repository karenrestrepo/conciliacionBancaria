package com.conciliacion.bancaria.domain.model;

import lombok.Builder;
import lombok.Getter;
import lombok.With;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** Acción que el agente propone. Solo se aplica cuando una persona la confirma. */
@Getter
@Builder
@With
public class PropuestaAgente {

    public static final String CRUZAR = "CRUZAR";
    public static final String GASTO_BANCARIO = "GASTO_BANCARIO";
    public static final String PROXIMO_MES = "PROXIMO_MES";
    public static final String CREAR_CONCILIACION = "CREAR_CONCILIACION";

    public static final String PENDIENTE = "PENDIENTE";
    public static final String APLICADA = "APLICADA";
    public static final String RECHAZADA = "RECHAZADA";
    /** Los datos cambiaron después de proponerla: ya no se puede aplicar. */
    public static final String OBSOLETA = "OBSOLETA";

    private final Long id;
    private final Long empresaId;
    /** Vacío en una conciliación por crear, hasta que se confirma. */
    private final Long idConciliacion;
    /** Solo para crear una conciliación; el período va en periodoDestino. */
    private final Long idCuenta;
    private final String tipo;
    private final Long idOrigen;
    private final List<Long> idsDestino;
    private final String periodoDestino;
    private final String explicacion;
    /** Detalle redactado por el servidor con los datos reales de las partidas. */
    private final String resumen;
    private final BigDecimal diferencia;
    /** Estado de las partidas al proponer, para detectar cambios antes de aplicar. */
    private final String huella;
    private final String estado;
    private final int version;
    private final Long idUsuarioCreador;
    private final Long idUsuarioDecide;
    private final LocalDateTime tsCreacion;
    private final LocalDateTime tsDecision;
}
