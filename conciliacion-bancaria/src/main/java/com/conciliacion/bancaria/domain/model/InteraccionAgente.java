package com.conciliacion.bancaria.domain.model;

import lombok.Builder;
import lombok.Getter;
import lombok.With;

import java.util.List;

/** Registro de cada mensaje al agente: qué se pidió, qué hizo y cuánto consumió. */
@Getter
@Builder
@With
public class InteraccionAgente {

    public static final String EN_PROCESO = "EN_PROCESO";
    public static final String OK = "OK";
    public static final String ERROR = "ERROR";

    private final Long id;
    private final Long empresaId;
    private final Long idUsuario;
    /** Identificador que pone la pantalla; repetirlo no vuelve a ejecutar nada. */
    private final String idMensaje;
    private final Long idConciliacion;
    private final String mensaje;
    private final String respuesta;
    private final String estado;
    private final String proveedor;
    private final String modelo;
    private final long tokensEntrada;
    private final long tokensSalida;
    private final List<String> herramientas;
    private final List<Long> propuestas;
    private final long duracionMs;
    private final List<AdjuntoAgente> adjuntos;
}
