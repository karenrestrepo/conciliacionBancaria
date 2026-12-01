package com.conciliacion.bancaria.domain.model;

/** Archivo que el asistente ofrece en la conversación; cada canal lo descarga o lo envía. */
public record AdjuntoAgente(String tipo, Long idConciliacion, String nombre, FiltrosReporte filtros) {

    public static final String PDF_PENDIENTES = "PDF_PENDIENTES";
}
