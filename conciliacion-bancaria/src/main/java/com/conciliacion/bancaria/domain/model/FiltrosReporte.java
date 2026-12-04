package com.conciliacion.bancaria.domain.model;

/**
 * Filtros del reporte de pendientes. Los mismos de la pantalla de partidas.
 *
 * @param origen           BANCARIO, CONTABLE o null para ambos
 * @param tipoMovimiento   DEBITO, CREDITO o null para ambos
 * @param incluirAnteriores agrega los pendientes de períodos anteriores
 */
public record FiltrosReporte(String origen, String tipoMovimiento, boolean incluirAnteriores) {
}
