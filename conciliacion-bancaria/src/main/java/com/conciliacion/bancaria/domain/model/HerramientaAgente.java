package com.conciliacion.bancaria.domain.model;

import java.util.Map;

/** Herramienta que el modelo puede pedir. La ejecuta siempre el servidor. */
public record HerramientaAgente(String nombre, String descripcion, Map<String, Object> esquema) {
}
