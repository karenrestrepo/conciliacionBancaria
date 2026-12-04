package com.conciliacion.bancaria.application.agente;

import com.conciliacion.bancaria.adapter.out.ia.ModeloAgenteSimuladoAdapter;
import com.conciliacion.bancaria.application.usecase.ReportePendientesUseCaseImpl;
import com.conciliacion.bancaria.domain.exception.RecursoNoEncontradoException;
import com.conciliacion.bancaria.domain.model.*;
import com.conciliacion.bancaria.domain.port.in.AgenteUseCase;
import com.conciliacion.bancaria.domain.port.in.CierreUseCase;
import com.conciliacion.bancaria.domain.port.in.ConciliacionUseCase;
import com.conciliacion.bancaria.domain.port.out.*;
import com.conciliacion.bancaria.shared.EstadoConciliacion;
import com.conciliacion.bancaria.shared.Rol;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@DisplayName("Chat: crear conciliación y reporte de pendientes")
class ChatCreacionYReporteTest {

    private static final long EMPRESA = 7L;
    private static final long USUARIO = 3L;

    private final ConciliacionRepositoryPort conciliacionRepo = mock(ConciliacionRepositoryPort.class);
    private final PartidaRepositoryPort partidaRepo = mock(PartidaRepositoryPort.class);
    private final CuentaRepositoryPort cuentaRepo = mock(CuentaRepositoryPort.class);
    private final ConciliacionUseCase conciliacionUseCase = mock(ConciliacionUseCase.class);
    private final ReportePdfPort pdf = mock(ReportePdfPort.class);
    private final AgenteTest.PropuestasEnMemoria propuestas = new AgenteTest.PropuestasEnMemoria();
    private final ObjectMapper mapper = new ObjectMapper();

    private ReportePendientesUseCaseImpl reportes;
    private HerramientasAgente herramientas;
    private PropuestaAgenteUseCaseImpl decisiones;

    @BeforeEach
    void preparar() {
        when(cuentaRepo.listarActivasPorEmpresa(EMPRESA)).thenReturn(List.of(Cuenta.builder()
                .id(1L).nombreBanco("Banco Ficticio").numeroCuenta("000123").build()));
        when(conciliacionRepo.buscarPorId(10L)).thenReturn(Optional.of(Conciliacion.builder()
                .id(10L).empresaId(EMPRESA).periodo("2026-11").idCuenta(1L).nombreBanco("Banco Ficticio")
                .estado(EstadoConciliacion.EN_REVISION).build()));
        when(pdf.generar(any(), any())).thenReturn(new byte[]{1});
        reportes = new ReportePendientesUseCaseImpl(conciliacionRepo, partidaRepo, pdf);
        herramientas = new HerramientasAgente(conciliacionRepo, partidaRepo, propuestas, cuentaRepo, reportes);
        decisiones = new PropuestaAgenteUseCaseImpl(propuestas, conciliacionRepo, partidaRepo,
                mock(CierreUseCase.class), cuentaRepo, conciliacionUseCase);
    }

    @Test
    @DisplayName("pedirlo en el chat solo propone; se crea al confirmar y una sola vez")
    void creaAlConfirmar() {
        when(conciliacionUseCase.iniciar("2026-12", USUARIO, 1L, EMPRESA))
                .thenReturn(Conciliacion.builder().id(11L).build());

        var respuesta = conversar("Crea la conciliación de diciembre 2026", Rol.CONTADOR);

        assertThat(respuesta.herramientas())
                .containsExactly("listar_cuentas:OK", "proponer_nueva_conciliacion:OK");
        PropuestaAgente p = respuesta.propuestas().get(0);
        assertThat(p.getPeriodoDestino()).isEqualTo("2026-12");
        verifyNoInteractions(conciliacionUseCase);

        PropuestaAgente aplicada = decisiones.confirmar(p.getId(), 1, EMPRESA, USUARIO);

        assertThat(aplicada.getIdConciliacion()).isEqualTo(11L);
        assertThatThrownBy(() -> decisiones.confirmar(p.getId(), 1, EMPRESA, USUARIO))
                .isInstanceOf(IllegalStateException.class);
        verify(conciliacionUseCase, times(1)).iniciar("2026-12", USUARIO, 1L, EMPRESA);
    }

    @Test
    @DisplayName("si el período ya existe al confirmar, no se crea")
    void periodoOcupado() {
        PropuestaAgente p = conversar("Crea la conciliación de 2026-12", Rol.CONTADOR).propuestas().get(0);
        when(conciliacionRepo.existePorPeriodoYCuenta("2026-12", 1L)).thenReturn(true);

        assertThat(decisiones.confirmar(p.getId(), 1, EMPRESA, USUARIO).getEstado()).isEqualTo("OBSOLETA");
        verifyNoInteractions(conciliacionUseCase);
    }

    @Test
    @DisplayName("no acepta cuentas de otra empresa ni períodos mal escritos; pedir dos veces no duplica")
    void datosDeLaCreacion() {
        var contexto = new HerramientasAgente.Contexto(EMPRESA, USUARIO, Rol.CONTADOR);

        assertThatThrownBy(() -> herramientas.ejecutar(contexto, "proponer_nueva_conciliacion",
                Map.of("id_cuenta", 99, "periodo", "2026-12")))
                .isInstanceOf(RecursoNoEncontradoException.class);
        assertThatThrownBy(() -> herramientas.ejecutar(contexto, "proponer_nueva_conciliacion",
                Map.of("id_cuenta", 1, "periodo", "12/2026")))
                .isInstanceOf(IllegalArgumentException.class);
        conversar("Crea la conciliación de 2026-12", Rol.CONTADOR);
        conversar("Crea la conciliación de 2026-12", Rol.CONTADOR);
        assertThat(propuestas.datos).hasSize(1);
        assertThat(herramientas.definiciones(Rol.FINANZAS)).extracting(HerramientaAgente::nombre)
                .contains("generar_pdf_pendientes").doesNotContain("proponer_nueva_conciliacion");
    }

    @Test
    @DisplayName("pedir el PDF devuelve el adjunto con el mismo nombre de la pantalla")
    void adjuntaPdf() {
        var respuesta = conversar("Dame el PDF de pendientes", Rol.FINANZAS);

        assertThat(respuesta.adjuntos()).hasSize(1);
        assertThat(respuesta.adjuntos().get(0).nombre())
                .isEqualTo("reporte-pendientes_banco-ficticio_2026-11.pdf");
    }

    @Test
    @DisplayName("el reporte filtra, ordena y da formato como la pantalla; otra empresa no lo obtiene")
    void contenidoDelReporte() {
        when(partidaRepo.buscarPorConciliacion(10L)).thenReturn(List.of(
                partida(1L, "CONTABLE", "CREDITO", "85000", 9, "PENDIENTE"),
                partida(2L, "BANCARIO", "DEBITO", "1200000", 3, "ARRASTRADA"),
                partida(3L, "BANCARIO", "DEBITO", "5", 4, "CRUZADA")));
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<List<String>>> filas = ArgumentCaptor.forClass(List.class);

        reportes.generar(10L, EMPRESA, new FiltrosReporte(null, null, false));

        verify(pdf).generar(eq("Banco Ficticio — Período conciliado: 2026-11"), filas.capture());
        assertThat(filas.getValue()).containsExactly(
                List.of("03/11/2026", "MOVIMIENTO 2", "-$1.200.000,00", "Bancario"),
                List.of("09/11/2026", "MOVIMIENTO 1", "+$85.000,00", "Contable"));
        assertThatThrownBy(() -> reportes.generar(10L, 99L, new FiltrosReporte(null, null, false)))
                .isInstanceOf(RecursoNoEncontradoException.class);
    }

    private PartidaConciliatoria partida(Long id, String origen, String tipo, String valor, int dia,
                                         String estado) {
        return PartidaConciliatoria.builder().id(id).idConciliacion(10L).tipoOrigen(origen).estado(estado)
                .fechaMovimiento(LocalDate.of(2026, 11, dia)).descripcionMovimiento("MOVIMIENTO " + id)
                .tipoMovimiento(tipo).montoMovimiento(new BigDecimal(valor)).build();
    }

    private AgenteUseCase.Respuesta conversar(String mensaje, Rol rol) {
        var agente = new AgenteUseCaseImpl(new ModeloAgenteSimuladoAdapter(mapper), herramientas,
                new AgenteTest.InteraccionesEnMemoria(), propuestas, mapper);
        return agente.conversar(new AgenteUseCase.Solicitud(
                EMPRESA, USUARIO, rol, "m" + System.nanoTime(), mensaje, 10L, List.of()));
    }
}
