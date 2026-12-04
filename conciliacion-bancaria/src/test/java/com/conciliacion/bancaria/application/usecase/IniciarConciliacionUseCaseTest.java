package com.conciliacion.bancaria.application.usecase;

import com.conciliacion.bancaria.domain.exception.RecursoNoEncontradoException;
import com.conciliacion.bancaria.domain.model.Conciliacion;
import com.conciliacion.bancaria.domain.port.out.ConciliacionRepositoryPort;
import com.conciliacion.bancaria.domain.port.out.EventLogPort;
import com.conciliacion.bancaria.shared.EstadoConciliacion;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("IniciarConciliacionUseCase — anulación")
class IniciarConciliacionUseCaseTest {

    @Mock private ConciliacionRepositoryPort conciliacionRepo;
    @Mock private EventLogPort eventLog;

    private IniciarConciliacionUseCase useCase;

    @BeforeEach
    void setUp() {
        useCase = new IniciarConciliacionUseCase(conciliacionRepo, eventLog);
    }

    private void existeCerradaDeLaEmpresa(Long empresaId) {
        when(conciliacionRepo.buscarPorId(1L)).thenReturn(Optional.of(Conciliacion.builder()
                .id(1L).empresaId(empresaId).periodo("2026-06").estado(EstadoConciliacion.CERRADA).build()));
    }

    @Test
    @DisplayName("anula una aprobada y deja rastro del estado anterior y el motivo")
    void anulaYRegistra() {
        existeCerradaDeLaEmpresa(5L);
        when(conciliacionRepo.guardar(any())).thenAnswer(i -> i.getArgument(0));

        Conciliacion resultado = useCase.anular(1L, 5L, 9L, "Archivo equivocado");

        assertThat(resultado.getEstado()).isEqualTo(EstadoConciliacion.ANULADA);
        verify(eventLog).annulConciliacion(1L, 9L, "CERRADA", "Archivo equivocado");
    }

    @Test
    @DisplayName("no permite anular la conciliación de otra empresa")
    void otraEmpresa() {
        existeCerradaDeLaEmpresa(5L);

        assertThatThrownBy(() -> useCase.anular(1L, 6L, 9L, "motivo"))
                .isInstanceOf(RecursoNoEncontradoException.class);
        verify(conciliacionRepo, never()).guardar(any());
    }
}
