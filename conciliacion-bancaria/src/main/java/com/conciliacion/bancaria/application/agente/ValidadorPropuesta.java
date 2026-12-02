package com.conciliacion.bancaria.application.agente;

import com.conciliacion.bancaria.domain.model.PartidaConciliatoria;
import com.conciliacion.bancaria.domain.model.PropuestaAgente;
import com.conciliacion.bancaria.domain.service.ClosureService;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Reglas que debe cumplir una propuesta, tanto al crearla como justo antes de aplicarla. */
final class ValidadorPropuesta {

    record Validada(BigDecimal diferencia, String huella, String resumen) {
    }

    private ValidadorPropuesta() {
    }

    static Validada validar(String tipo, Long idOrigen, List<Long> idsDestino, String periodoDestino,
                            String periodoActual, List<PartidaConciliatoria> partidas) {
        Map<Long, PartidaConciliatoria> porId = partidas.stream()
                .collect(Collectors.toMap(PartidaConciliatoria::getId, p -> p));
        PartidaConciliatoria origen = exigirPendiente(porId, idOrigen);
        List<PartidaConciliatoria> destinos = new ArrayList<>();
        BigDecimal diferencia = null;

        switch (tipo) {
            case PropuestaAgente.CRUZAR -> {
                if (idsDestino.isEmpty()) {
                    throw new IllegalArgumentException("Un cruce necesita al menos una partida de destino");
                }
                if (new LinkedHashSet<>(idsDestino).size() != idsDestino.size() || idsDestino.contains(idOrigen)) {
                    throw new IllegalArgumentException("Hay partidas repetidas en el cruce");
                }
                BigDecimal total = BigDecimal.ZERO;
                for (Long id : idsDestino) {
                    PartidaConciliatoria destino = exigirPendiente(porId, id);
                    if (destino.getTipoOrigen().equals(origen.getTipoOrigen())) {
                        throw new IllegalArgumentException(
                                "Un cruce une movimientos del banco con movimientos contables");
                    }
                    destinos.add(destino);
                    total = total.add(destino.getMontoMovimiento());
                }
                diferencia = origen.getMontoMovimiento().subtract(total);
            }
            case PropuestaAgente.GASTO_BANCARIO -> {
                // El primero va en «origen»; si son varios, el resto va en «destinos» (sin límite).
                if (new LinkedHashSet<>(idsDestino).size() != idsDestino.size() || idsDestino.contains(idOrigen)) {
                    throw new IllegalArgumentException("Hay partidas repetidas en la propuesta");
                }
                exigirGastoBancario(origen);
                for (Long id : idsDestino) {
                    PartidaConciliatoria otra = exigirPendiente(porId, id);
                    exigirGastoBancario(otra);
                    destinos.add(otra);
                }
            }
            case PropuestaAgente.PROXIMO_MES -> {
                exigirSinDestinos(idsDestino);
                if (periodoDestino == null || !periodoDestino.matches("\\d{4}-(0[1-9]|1[0-2])")
                        || !YearMonth.parse(periodoDestino).isAfter(YearMonth.parse(periodoActual))) {
                    throw new IllegalArgumentException(
                            "El período de destino debe tener formato AAAA-MM y ser posterior a " + periodoActual);
                }
            }
            default -> throw new IllegalArgumentException("Tipo de propuesta no válido: " + tipo);
        }

        List<PartidaConciliatoria> todas = new ArrayList<>();
        todas.add(origen);
        todas.addAll(destinos);
        String huella = todas.stream()
                .map(p -> p.getId() + ":" + p.getEstado() + ":" + p.getMontoMovimiento().stripTrailingZeros().toPlainString())
                .sorted()
                .collect(Collectors.joining(";"));
        String resumen = todas.stream().map(ValidadorPropuesta::describir).collect(Collectors.joining("\n"));
        return new Validada(diferencia, huella, resumen);
    }

    static String describir(PartidaConciliatoria p) {
        return "#" + p.getId() + " · " + ("BANCARIO".equals(p.getTipoOrigen()) ? "Banco" : "Contable")
                + " · " + p.getFechaMovimiento() + " · " + p.getDescripcionMovimiento()
                + " · " + p.getTipoMovimiento() + " " + p.getMontoMovimiento().toPlainString();
    }

    private static void exigirGastoBancario(PartidaConciliatoria p) {
        if (!"BANCARIO".equals(p.getTipoOrigen())) {
            throw new IllegalArgumentException("Solo un movimiento del banco puede ser gasto bancario");
        }
        if (ClosureService.GASTOS_AGRUPADOS.equals(p.getDescripcionMovimiento())) {
            throw new IllegalArgumentException(ClosureService.MENSAJE_YA_AGRUPADO);
        }
    }

    private static void exigirSinDestinos(List<Long> idsDestino) {
        if (!idsDestino.isEmpty()) {
            throw new IllegalArgumentException("Esta propuesta se hace sobre una sola partida");
        }
    }

    private static PartidaConciliatoria exigirPendiente(Map<Long, PartidaConciliatoria> porId, Long id) {
        PartidaConciliatoria partida = porId.get(id);
        if (partida == null) {
            throw new IllegalArgumentException("La partida " + id + " no existe en esta conciliación");
        }
        if (!"PENDIENTE".equals(partida.getEstado())) {
            throw new IllegalArgumentException("La partida " + id + " ya no está pendiente");
        }
        if (partida.getMontoMovimiento() == null) {
            throw new IllegalArgumentException("La partida " + id + " no tiene un valor registrado");
        }
        return partida;
    }
}
