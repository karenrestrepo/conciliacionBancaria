package com.conciliacion.bancaria.domain.model;

import com.conciliacion.bancaria.domain.exception.InvalidStateTransitionException;
import com.conciliacion.bancaria.shared.EstadoConciliacion;
import lombok.Builder;
import lombok.Getter;
import lombok.With;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Getter
@Builder
@With
public class Conciliacion {

    private final Long id;
    private final Long empresaId;
    private final String periodo;               // formato YYYY-MM
    private final Long idCuenta;
    private final String numeroCuenta;
    private final String tipoCuenta;
    private final Long idBanco;
    private final String nombreBanco;
    private final EstadoConciliacion estado;
    private final Long idUsuarioCreador;
    private final Long idUsuarioAprobador;
    private final LocalDateTime tsCreacion;
    private final LocalDateTime tsCierre;
    private final BigDecimal saldoExtracto;
    private final BigDecimal saldoAuxiliar;
    private final BigDecimal diferenciaSaldo;
    private final String motivoAnulacion;
    private final Long idUsuarioAnulador;
    private final LocalDateTime tsAnulacion;
    private final List<Movimiento> movimientosBancarios;
    private final List<Movimiento> movimientosContables;
    private final List<Sugerencia> sugerencias;
    private final List<PartidaConciliatoria> partidas;

    // ── Máquina de estados (TRD RT-04) ───────────────────────────────────────
    // BORRADOR → EN_REVISION → CERRADA, y cualquiera de las tres → ANULADA

    public Conciliacion pasarAEnRevision() {
        if (this.estado != EstadoConciliacion.BORRADOR) {
            throw new InvalidStateTransitionException(this.estado, EstadoConciliacion.EN_REVISION);
        }
        return this.withEstado(EstadoConciliacion.EN_REVISION);
    }

    public Conciliacion cerrar(Long idAprobador, BigDecimal saldoExtracto,
                               BigDecimal saldoAuxiliar) {
        if (this.estado != EstadoConciliacion.EN_REVISION) {
            throw new InvalidStateTransitionException(this.estado, EstadoConciliacion.CERRADA);
        }
        BigDecimal diferencia = saldoExtracto.subtract(saldoAuxiliar);
        return this
                .withEstado(EstadoConciliacion.CERRADA)
                .withIdUsuarioAprobador(idAprobador)
                .withTsCierre(LocalDateTime.now())
                .withSaldoExtracto(saldoExtracto)
                .withSaldoAuxiliar(saldoAuxiliar)
                .withDiferenciaSaldo(diferencia);
    }

    /** Anula en cualquier estado. Los movimientos se conservan como historial. */
    public Conciliacion anular(Long idUsuario, String motivo) {
        if (this.estado == EstadoConciliacion.ANULADA) {
            throw new InvalidStateTransitionException(this.estado, EstadoConciliacion.ANULADA);
        }
        if (motivo == null || motivo.isBlank()) {
            throw new IllegalArgumentException("Indique el motivo de la anulación");
        }
        return this
                .withEstado(EstadoConciliacion.ANULADA)
                .withMotivoAnulacion(motivo.trim())
                .withIdUsuarioAnulador(idUsuario)
                .withTsAnulacion(LocalDateTime.now());
    }

    /** Una conciliación cerrada o anulada no admite cargas, cruces ni otras decisiones. */
    public void exigirModificable() {
        if (this.estado == EstadoConciliacion.CERRADA || this.estado == EstadoConciliacion.ANULADA) {
            throw new IllegalStateException("La conciliación está "
                    + (this.estado == EstadoConciliacion.CERRADA ? "cerrada" : "anulada")
                    + " y no admite cambios");
        }
    }

    public boolean esCerrada() {
        return this.estado == EstadoConciliacion.CERRADA;
    }

    public boolean tieneParidasPendientesSinJustificar() {
        if (partidas == null) return false;
        return partidas.stream()
                .filter(p -> "PENDIENTE".equals(p.getEstado()))
                .anyMatch(p -> !p.estaJustificada());
    }
}