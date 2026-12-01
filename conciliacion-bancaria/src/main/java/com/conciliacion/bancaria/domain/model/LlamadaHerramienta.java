package com.conciliacion.bancaria.domain.model;

import java.util.Map;

public record LlamadaHerramienta(String id, String nombre, Map<String, Object> argumentos) {
}
