package com.conciliacion.bancaria.domain.model;

import java.util.List;
import java.util.Map;

/**
 * Un turno del modelo. {@code contenido} son los bloques originales, que se devuelven
 * sin cambios en la siguiente llamada.
 */
public record RespuestaModelo(String texto, List<LlamadaHerramienta> llamadas,
                              List<Map<String, Object>> contenido, String modelo,
                              long tokensEntrada, long tokensSalida) {
}
