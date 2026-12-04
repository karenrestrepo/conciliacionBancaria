package com.conciliacion.bancaria.domain.service;

import com.conciliacion.bancaria.domain.model.Movimiento;
import com.conciliacion.bancaria.domain.model.PartidaConciliatoria;
import com.conciliacion.bancaria.domain.port.out.MovimientoRepositoryPort;
import com.conciliacion.bancaria.domain.port.out.PartidaRepositoryPort;
import com.conciliacion.bancaria.shared.EstadoMovimiento;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class GastosAgrupadosTest {

    private final PartidaRepositoryPort partidaRepo = mock(PartidaRepositoryPort.class);
    private final MovimientoRepositoryPort movimientoRepo = mock(MovimientoRepositoryPort.class);
    // Los demás puertos no intervienen: se crean como simulacros según el constructor.
    private final ClosureService servicio = crear();

    @Test
    @DisplayName("marcar el total agrupado se rechaza y no cambia nada")
    void rechazaElAgrupado() {
        preparar("GASTOS BANCARIOS AGRUPADOS", "8500");

        assertThatThrownBy(() -> servicio.cruzarPartidas(1L, List.of(), "GASTO_BANCARIO", 10L))
                .isInstanceOf(IllegalStateException.class);

        verify(movimientoRepo, never()).actualizarEstadoBancario(any(), any());
        verify(partidaRepo, never()).actualizar(any());
    }

    @Test
    @DisplayName("lo ya cruzado con el auxiliar no vuelve a quedar pendiente")
    void soloQuedaPendienteLoNoCruzado() {
        preparar("COMISION", "3000");
        when(movimientoRepo.sumAgrupadosPorTipo(10L, "DEBITO")).thenReturn(new BigDecimal("11500"));
        when(movimientoRepo.sumSinteticosCruzadosPorTipo(10L, "DEBITO")).thenReturn(new BigDecimal("8500"));

        servicio.cruzarPartidas(1L, List.of(), "GASTO_BANCARIO", 10L);

        verify(movimientoRepo).actualizarMontoSintetico(Mockito.eq(10L), Mockito.eq("DEBITO"),
                argThat(v -> v.compareTo(new BigDecimal("3000")) == 0));
    }

    private void preparar(String descripcion, String valor) {
        when(partidaRepo.buscarPorId(1L)).thenReturn(Optional.of(PartidaConciliatoria.builder()
                .id(1L).idConciliacion(10L).idMovimiento(100L).tipoOrigen("BANCARIO").estado("PENDIENTE").build()));
        when(movimientoRepo.buscarBancariosPorIds(List.of(100L))).thenReturn(List.of(Movimiento.builder()
                .id(100L).fecha(LocalDate.of(2026, 11, 15)).descripcion(descripcion).monto(new BigDecimal(valor))
                .tipo("DEBITO").estado(EstadoMovimiento.PENDIENTE).build()));
        when(movimientoRepo.actualizarMontoSintetico(any(), any(), any())).thenReturn(1);
        when(partidaRepo.actualizar(any())).thenAnswer(i -> i.getArgument(0));
    }

    private ClosureService crear() {
        var constructor = ClosureService.class.getConstructors()[0];
        Object[] argumentos = java.util.Arrays.stream(constructor.getParameterTypes())
                .map(tipo -> tipo == PartidaRepositoryPort.class ? partidaRepo
                        : tipo == MovimientoRepositoryPort.class ? movimientoRepo : mock(tipo))
                .toArray();
        try {
            return (ClosureService) constructor.newInstance(argumentos);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }
}
