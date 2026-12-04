package com.conciliacion.bancaria.application.usecase;

import com.conciliacion.bancaria.domain.exception.RecursoNoEncontradoException;
import com.conciliacion.bancaria.domain.model.ArchivoGenerado;
import com.conciliacion.bancaria.domain.model.Conciliacion;
import com.conciliacion.bancaria.domain.model.FiltrosReporte;
import com.conciliacion.bancaria.domain.model.PartidaConciliatoria;
import com.conciliacion.bancaria.domain.port.in.ReportePendientesUseCase;
import com.conciliacion.bancaria.domain.port.out.ConciliacionRepositoryPort;
import com.conciliacion.bancaria.domain.port.out.PartidaRepositoryPort;
import com.conciliacion.bancaria.domain.port.out.ReportePdfPort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.text.Normalizer;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/** Mismo contenido que el reporte de pendientes de la pantalla de partidas. */
@Service
@RequiredArgsConstructor
public class ReportePendientesUseCaseImpl implements ReportePendientesUseCase {

    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final ConciliacionRepositoryPort conciliacionRepo;
    private final PartidaRepositoryPort partidaRepo;
    private final ReportePdfPort pdf;

    @Override
    @Transactional(readOnly = true)
    public String nombreArchivo(Long idConciliacion, Long empresaId) {
        return nombre(conciliacion(idConciliacion, empresaId));
    }

    @Override
    @Transactional(readOnly = true)
    public ArchivoGenerado generar(Long idConciliacion, Long empresaId, FiltrosReporte filtros) {
        Conciliacion c = conciliacion(idConciliacion, empresaId);
        String nombre = nombre(c);
        List<PartidaConciliatoria> partidas = new ArrayList<>(
                partidaRepo.buscarPorConciliacion(c.getId()).stream().filter(this::visible).toList());
        if (filtros.incluirAnteriores()) {
            partidas.addAll(partidaRepo.buscarPendientesDeOtrasConciliaciones(c.getIdCuenta(), c.getId()));
        }
        List<List<String>> filas = partidas.stream()
                .filter(p -> filtros.origen() == null || filtros.origen().equals(p.getTipoOrigen()))
                .filter(p -> filtros.tipoMovimiento() == null
                        || filtros.tipoMovimiento().equals(p.getTipoMovimiento()))
                .sorted(Comparator.comparing(p -> p.getFechaMovimiento() == null
                        ? "" : p.getFechaMovimiento().toString()))
                .map(this::fila)
                .toList();
        String titulo = c.getNombreBanco() + " — Período conciliado: " + c.getPeriodo();
        return new ArchivoGenerado(nombre, pdf.generar(titulo, filas));
    }

    /** Pendientes, dejadas para después y cruces incompletos. */
    private boolean visible(PartidaConciliatoria p) {
        return "PENDIENTE".equals(p.getEstado()) || "ARRASTRADA".equals(p.getEstado())
                || ("CRUZADA".equals(p.getEstado()) && p.getJustificacion() != null
                    && p.getJustificacion().startsWith("INCOMPLETO|"));
    }

    private List<String> fila(PartidaConciliatoria p) {
        BigDecimal valor = p.getMontoMovimiento() == null ? BigDecimal.ZERO : p.getMontoMovimiento().abs();
        var simbolos = DecimalFormatSymbols.getInstance(Locale.ROOT);
        simbolos.setGroupingSeparator('.');
        simbolos.setDecimalSeparator(',');
        String numero = new DecimalFormat("#,##0.00", simbolos).format(valor.setScale(2, RoundingMode.HALF_UP));
        return List.of(
                p.getFechaMovimiento() == null ? "" : FECHA.format(p.getFechaMovimiento()),
                p.getDescripcionMovimiento() == null ? "" : p.getDescripcionMovimiento(),
                ("DEBITO".equals(p.getTipoMovimiento()) ? "-$" : "+$") + numero,
                "BANCARIO".equals(p.getTipoOrigen()) ? "Bancario" : "Contable");
    }

    private String nombre(Conciliacion c) {
        if (c.getNombreBanco() == null || c.getPeriodo() == null) {
            throw new IllegalStateException("La conciliación no tiene banco o período cargado");
        }
        String banco = Normalizer.normalize(c.getNombreBanco(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).trim()
                .replaceAll("\\s+", "-").replaceAll("[^a-z0-9-]", "");
        return "reporte-pendientes_" + banco + "_" + c.getPeriodo() + ".pdf";
    }

    private Conciliacion conciliacion(Long id, Long empresaId) {
        return conciliacionRepo.buscarPorId(id)
                .filter(c -> Objects.equals(c.getEmpresaId(), empresaId))
                .orElseThrow(() -> new RecursoNoEncontradoException("Conciliación no encontrada: " + id));
    }
}
