package com.conciliacion.bancaria.application.agente;

import com.conciliacion.bancaria.domain.exception.CsvValidationException;
import com.conciliacion.bancaria.domain.exception.RecursoNoEncontradoException;
import com.conciliacion.bancaria.domain.model.*;
import com.conciliacion.bancaria.domain.port.in.ArchivoChatUseCase.Estado;
import com.conciliacion.bancaria.domain.port.in.ArchivoChatUseCase.Persona;
import com.conciliacion.bancaria.domain.port.in.ArchivoChatUseCase.Tipo;
import com.conciliacion.bancaria.domain.port.in.JobStatusUseCase;
import com.conciliacion.bancaria.domain.port.in.LecturaAuxiliarIaUseCase;
import com.conciliacion.bancaria.domain.port.in.LecturaIaUseCase;
import com.conciliacion.bancaria.domain.port.out.*;
import com.conciliacion.bancaria.shared.Rol;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.*;

@DisplayName("Archivos desde el chat")
class ArchivoChatTest {

    private static final Persona CONTADORA = new Persona(7L, 3L, Rol.CONTADOR);
    private static final byte[] ARCHIVO = {1, 2, 3};

    private final LecturaIaUseCase extracto = mock(LecturaIaUseCase.class);
    private final LecturaAuxiliarIaUseCase auxiliar = mock(LecturaAuxiliarIaUseCase.class);
    private final JobStatusUseCase jobs = mock(JobStatusUseCase.class);
    private final ConciliacionRepositoryPort conciliacionRepo = mock(ConciliacionRepositoryPort.class);
    private ArchivoChatUseCaseImpl archivos;

    @BeforeEach
    void preparar() {
        when(conciliacionRepo.buscarPorId(10L)).thenReturn(Optional.of(
                Conciliacion.builder().id(10L).empresaId(7L).build()));
        archivos = new ArchivoChatUseCaseImpl(extracto, auxiliar, jobs, conciliacionRepo,
                mock(MovimientoRepositoryPort.class), mock(PartidaRepositoryPort.class),
                mock(SugerenciaRepositoryPort.class));
    }

    @Test
    @DisplayName("si la lectura cuadra se carga y espera a que el motor termine")
    void cargaDirecta() {
        when(extracto.procesar(10L, ARCHIVO)).thenReturn(lectura(ResultadoLectura.Estado.CARGADO, "j1"));
        when(jobs.obtenerEstado("j1")).thenReturn(new JobStatusUseCase.JobStatus("j1", "COMPLETED", 100, null));

        var r = archivos.cargar(CONTADORA, 10L, Tipo.EXTRACTO, ARCHIVO);

        assertThat(r.estado()).isEqualTo(Estado.CARGADO);
        assertThat(r.token()).isNull();
        assertThat(r.texto()).contains("Falta cargar el extracto");
        verify(jobs).obtenerEstado("j1");
    }

    @Test
    @DisplayName("lo que no se puede verificar espera confirmación, una sola vez y de la misma persona")
    void confirmaUnaVez() {
        when(extracto.procesar(10L, ARCHIVO))
                .thenReturn(lectura(ResultadoLectura.Estado.REQUIERE_CONFIRMACION, null));

        var r = archivos.cargar(CONTADORA, 10L, Tipo.EXTRACTO, ARCHIVO);

        assertThat(r.texto()).contains("No se ha cargado nada", "PAGO FICTICIO");
        verify(extracto, never()).confirmar(any(), any(), anyBoolean());
        assertThatThrownBy(() -> archivos.confirmar(new Persona(7L, 4L, Rol.CONTADOR), r.token()))
                .isInstanceOf(IllegalStateException.class);

        archivos.confirmar(CONTADORA, r.token());

        assertThatThrownBy(() -> archivos.confirmar(CONTADORA, r.token()))
                .isInstanceOf(IllegalStateException.class);
        verify(extracto, times(1)).confirmar(any(), any(), anyBoolean());
    }

    @Test
    @DisplayName("descartar no carga nada")
    void descarta() {
        when(extracto.procesar(10L, ARCHIVO))
                .thenReturn(lectura(ResultadoLectura.Estado.REQUIERE_CONFIRMACION, null));
        var r = archivos.cargar(CONTADORA, 10L, Tipo.EXTRACTO, ARCHIVO);

        archivos.descartar(CONTADORA, r.token());

        assertThatThrownBy(() -> archivos.confirmar(CONTADORA, r.token()))
                .isInstanceOf(IllegalStateException.class);
        verify(extracto, never()).confirmar(any(), any(), anyBoolean());
    }

    @Test
    @DisplayName("si el servicio de IA falla, se informa y no se carga")
    void fallaDeLaLectura() {
        when(auxiliar.procesar(10L, ARCHIVO))
                .thenThrow(new CsvValidationException("El servicio de IA no está disponible"));

        var r = archivos.cargar(CONTADORA, 10L, Tipo.AUXILIAR, ARCHIVO);

        assertThat(r.estado()).isEqualTo(Estado.RECHAZADO);
        assertThat(r.texto()).contains("no está disponible");
    }

    @Test
    @DisplayName("ni otra empresa ni un rol sin permiso pueden cargar")
    void permisos() {
        assertThatThrownBy(() -> archivos.cargar(new Persona(99L, 3L, Rol.CONTADOR), 10L, Tipo.EXTRACTO, ARCHIVO))
                .isInstanceOf(RecursoNoEncontradoException.class);
        assertThatThrownBy(() -> archivos.cargar(new Persona(7L, 3L, Rol.FINANZAS), 10L, Tipo.EXTRACTO, ARCHIVO))
                .isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(extracto);
    }

    private ResultadoLectura lectura(ResultadoLectura.Estado estado, String jobId) {
        var leido = LecturaExtracto.builder().movimientos(List.of(LecturaExtracto.MovimientoLeido.builder()
                .fecha("2026-11-03").descripcion("PAGO FICTICIO").tipo("DEBITO")
                .monto(new BigDecimal("1000")).build())).build();
        return ResultadoLectura.builder().estado(estado).mensaje("Resultado de la lectura").jobId(jobId)
                .revision(RevisionLectura.builder().lectura(leido)
                        .errores(List.of()).advertencias(List.of()).build())
                .build();
    }
}
