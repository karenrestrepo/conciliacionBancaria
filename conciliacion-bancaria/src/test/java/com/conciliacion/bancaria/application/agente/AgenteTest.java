package com.conciliacion.bancaria.application.agente;

import com.conciliacion.bancaria.adapter.out.ia.ModeloAgenteSimuladoAdapter;
import com.conciliacion.bancaria.domain.exception.CsvValidationException;
import com.conciliacion.bancaria.domain.exception.RecursoNoEncontradoException;
import com.conciliacion.bancaria.domain.model.*;
import com.conciliacion.bancaria.domain.port.in.AgenteUseCase;
import com.conciliacion.bancaria.domain.port.in.CierreUseCase;
import com.conciliacion.bancaria.domain.port.in.ConciliacionUseCase;
import com.conciliacion.bancaria.domain.port.in.ReportePendientesUseCase;
import com.conciliacion.bancaria.domain.port.out.*;
import com.conciliacion.bancaria.shared.EstadoConciliacion;
import com.conciliacion.bancaria.shared.Rol;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.AdditionalAnswers.delegatesTo;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@DisplayName("Agente de conciliación")
class AgenteTest {

    private static final long EMPRESA = 7L;
    private static final long USUARIO = 3L;

    private final ConciliacionRepositoryPort conciliacionRepo = mock(ConciliacionRepositoryPort.class);
    private final PartidaRepositoryPort partidaRepo = mock(PartidaRepositoryPort.class);
    private final CierreUseCase cierre = mock(CierreUseCase.class);
    private final PropuestasEnMemoria propuestas = new PropuestasEnMemoria();
    private final InteraccionesEnMemoria interacciones = new InteraccionesEnMemoria();
    private final ObjectMapper mapper = new ObjectMapper();
    private final List<PartidaConciliatoria> partidas = new ArrayList<>();

    private HerramientasAgente herramientas;
    private PropuestaAgenteUseCaseImpl decisiones;

    @BeforeEach
    void preparar() {
        conciliacion(EMPRESA, EstadoConciliacion.EN_REVISION);
        // Un pago del banco que corresponde a dos registros contables (datos ficticios).
        partidas.add(partida(1L, "BANCARIO", "300000"));
        partidas.add(partida(2L, "CONTABLE", "100000"));
        partidas.add(partida(3L, "CONTABLE", "200000"));
        when(partidaRepo.buscarPorConciliacion(10L)).thenAnswer(i -> List.copyOf(partidas));
        herramientas = new HerramientasAgente(conciliacionRepo, partidaRepo, propuestas,
                mock(CuentaRepositoryPort.class), mock(ReportePendientesUseCase.class));
        decisiones = new PropuestaAgenteUseCaseImpl(propuestas, conciliacionRepo, partidaRepo, cierre,
                mock(CuentaRepositoryPort.class), mock(ConciliacionUseCase.class));
    }

    @Test
    @DisplayName("la propuesta de una persona no la ve ni la decide otra")
    void propuestasPorPersona() {
        PropuestaAgente p = agente(simulado()).conversar(solicitud("m1", "Proponme un cruce", Rol.CONTADOR))
                .propuestas().get(0);

        assertThat(decisiones.listar(10L, EMPRESA, USUARIO + 1)).isEmpty();
        assertThat(decisiones.listar(10L, EMPRESA, USUARIO)).hasSize(1);
        assertThatThrownBy(() -> decisiones.confirmar(p.getId(), 1, EMPRESA, USUARIO + 1))
                .isInstanceOf(RecursoNoEncontradoException.class);
    }

    @Test
    @DisplayName("caso normal: propone el cruce de un pago con dos registros sin aplicarlo")
    void proponeSinAplicar() {
        var respuesta = agente(simulado()).conversar(solicitud("m1", "Proponme un cruce", Rol.CONTADOR));

        assertThat(respuesta.error()).isFalse();
        assertThat(respuesta.herramientas()).containsExactly("buscar_coincidencias:OK", "proponer_cruce:OK");
        assertThat(respuesta.propuestas()).hasSize(1);
        PropuestaAgente propuesta = respuesta.propuestas().get(0);
        assertThat(propuesta.getEstado()).isEqualTo("PENDIENTE");
        assertThat(propuesta.getIdOrigen()).isEqualTo(1L);
        assertThat(propuesta.getIdsDestino()).containsExactly(2L, 3L);
        assertThat(propuesta.getDiferencia()).isEqualByComparingTo("0");
        verifyNoInteractions(cierre);
    }

    @Test
    @DisplayName("el asistente consulta el estado real de las propuestas ya decididas")
    void consultaEstadoDePropuestas() {
        PropuestaAgente p = proponer();
        decisiones.confirmar(p.getId(), 1, EMPRESA, USUARIO);

        var respuesta = agente(simulado()).conversar(solicitud("m9", "Ya aprobé las propuestas", Rol.FINANZAS));

        assertThat(respuesta.herramientas()).containsExactly("listar_propuestas:OK");
        assertThat(respuesta.texto()).contains("APLICADA");
    }

    @Test
    @DisplayName("el total de gastos agrupados no se puede proponer como gasto bancario")
    void agrupadoNoEsGasto() {
        partidas.set(0, partidas.get(0).withDescripcionMovimiento("GASTOS BANCARIOS AGRUPADOS"));
        var contexto = new HerramientasAgente.Contexto(EMPRESA, USUARIO, Rol.CONTADOR);

        assertThatThrownBy(() -> herramientas.ejecutar(contexto, "proponer_gasto_bancario",
                Map.of("id_conciliacion", 10, "id_partida", 1, "explicacion", "x")))
                .hasMessageContaining("ya es el total");
        assertThat(propuestas.datos).isEmpty();
    }

    @Test
    @DisplayName("confirmar aplica una sola vez, aunque se confirme dos veces")
    void confirmaUnaVez() {
        PropuestaAgente p = proponer();

        PropuestaAgente aplicada = decisiones.confirmar(p.getId(), 1, EMPRESA, USUARIO);

        assertThat(aplicada.getEstado()).isEqualTo("APLICADA");
        assertThatThrownBy(() -> decisiones.confirmar(p.getId(), 1, EMPRESA, USUARIO))
                .isInstanceOf(IllegalStateException.class);
        verify(cierre, times(1)).cruzarPartidas(10L, 1L, List.of(2L, 3L), "CRUZAR");
    }

    @Test
    @DisplayName("si las partidas cambiaron, la propuesta queda obsoleta y no se aplica")
    void obsoleta() {
        PropuestaAgente p = proponer();
        partidas.set(1, partidas.get(1).withEstado("CRUZADA"));

        assertThat(decisiones.confirmar(p.getId(), 1, EMPRESA, USUARIO).getEstado()).isEqualTo("OBSOLETA");
        verifyNoInteractions(cierre);
    }

    @Test
    @DisplayName("una conciliación aprobada después de proponer ya no se modifica")
    void conciliacionCerradaDespues() {
        PropuestaAgente p = proponer();
        conciliacion(EMPRESA, EstadoConciliacion.CERRADA);

        assertThat(decisiones.confirmar(p.getId(), 1, EMPRESA, USUARIO).getEstado()).isEqualTo("OBSOLETA");
        verifyNoInteractions(cierre);
    }

    @Test
    @DisplayName("rechazar no cambia nada y una versión vieja no sirve")
    void rechaza() {
        PropuestaAgente p = proponer();

        assertThatThrownBy(() -> decisiones.rechazar(p.getId(), 9, EMPRESA, USUARIO))
                .isInstanceOf(IllegalStateException.class);
        assertThat(decisiones.rechazar(p.getId(), 1, EMPRESA, USUARIO).getEstado()).isEqualTo("RECHAZADA");
        verifyNoInteractions(cierre);
    }

    @Test
    @DisplayName("otra empresa no ve ni decide propuestas ajenas")
    void otraEmpresa() {
        PropuestaAgente p = proponer();

        assertThatThrownBy(() -> decisiones.confirmar(p.getId(), 1, 99L, USUARIO))
                .isInstanceOf(RecursoNoEncontradoException.class);
        assertThatThrownBy(() -> herramientas.ejecutar(new HerramientasAgente.Contexto(99L, USUARIO, Rol.ADMIN),
                "listar_pendientes", Map.of("id_conciliacion", 10)))
                .isInstanceOf(RecursoNoEncontradoException.class);
    }

    @Test
    @DisplayName("mensaje repetido: no vuelve a llamar al modelo ni duplica la propuesta")
    void mensajeRepetido() {
        // Se observa a través de la interfaz: Mockito no puede espiar la clase con Java 25.
        ModeloAgentePort modelo = mock(ModeloAgentePort.class, delegatesTo(simulado()));
        var agente = agente(modelo);
        var primera = agente.conversar(solicitud("m1", "Proponme un cruce", Rol.CONTADOR));
        clearInvocations(modelo);

        var segunda = agente.conversar(solicitud("m1", "Proponme un cruce", Rol.CONTADOR));
        var tercera = agente.conversar(solicitud("m2", "Proponme un cruce", Rol.CONTADOR));

        assertThat(segunda.repetido()).isTrue();
        assertThat(segunda.texto()).isEqualTo(primera.texto());
        assertThat(tercera.propuestas().get(0).getId()).isEqualTo(primera.propuestas().get(0).getId());
        assertThat(propuestas.datos).hasSize(1);
        // Solo el mensaje nuevo (m2) llegó al modelo.
        verify(modelo, times(3)).responder(any(), any(), any());
    }

    @Test
    @DisplayName("finanzas consulta, pero no puede proponer ni forzando la herramienta")
    void sinPermisoParaProponer() {
        assertThat(herramientas.definiciones(Rol.FINANZAS))
                .extracting(HerramientaAgente::nombre).noneMatch(n -> n.startsWith("proponer"));
        ModeloAgentePort terco = guion(llamada("proponer_cruce",
                Map.of("id_conciliacion", 10, "id_origen", 1, "ids_destino", List.of(2), "explicacion", "x")),
                texto("no pude"));

        var respuesta = agente(terco).conversar(solicitud("m1", "crúzalo", Rol.FINANZAS));

        assertThat(respuesta.herramientas()).containsExactly("proponer_cruce:ERROR");
        assertThat(propuestas.datos).isEmpty();
    }

    @Test
    @DisplayName("datos inventados o incompletos se rechazan sin guardar nada")
    void datosInvalidos() {
        var contexto = new HerramientasAgente.Contexto(EMPRESA, USUARIO, Rol.CONTADOR);

        for (Map<String, Object> args : List.<Map<String, Object>>of(
                Map.of("id_conciliacion", 10, "id_origen", 1, "ids_destino", List.of(999)),
                Map.of("id_conciliacion", 10, "id_origen", 2, "ids_destino", List.of(3)),
                Map.of("id_conciliacion", 10, "id_origen", 1, "ids_destino", List.of(2, 2)),
                Map.of("id_conciliacion", 10, "id_origen", 1))) {
            assertThatThrownBy(() -> herramientas.ejecutar(contexto, "proponer_cruce", args))
                    .isInstanceOf(IllegalArgumentException.class);
        }
        assertThatThrownBy(() -> herramientas.ejecutar(contexto, "proponer_proximo_mes",
                Map.of("id_conciliacion", 10, "id_partida", 1, "periodo_destino", "2026-10")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(propuestas.datos).isEmpty();
    }

    @Test
    @DisplayName("falla de una herramienta: se informa al modelo sin detalles internos")
    void fallaHerramienta() {
        when(partidaRepo.buscarPorConciliacion(10L)).thenThrow(new RuntimeException("clave secreta de la base"));

        var respuesta = agente(simulado()).conversar(solicitud("m1", "¿Qué falta?", Rol.CONTADOR));

        assertThat(respuesta.herramientas()).containsExactly("listar_pendientes:ERROR");
        assertThat(respuesta.texto()).contains("No pude").doesNotContain("secreta");
    }

    @Test
    @DisplayName("falla del modelo: queda registrado como error y se puede reintentar")
    void fallaModelo() {
        ModeloAgentePort modelo = mock(ModeloAgentePort.class);
        when(modelo.proveedor()).thenReturn("claude");
        when(modelo.responder(any(), any(), any()))
                .thenThrow(new CsvValidationException("El servicio de IA no está disponible"))
                .thenReturn(texto("listo"));
        var agente = agente(modelo);

        var primera = agente.conversar(solicitud("m1", "resumen", Rol.CONTADOR));
        var reintento = agente.conversar(solicitud("m1", "resumen", Rol.CONTADOR));

        assertThat(primera.error()).isTrue();
        assertThat(primera.texto()).contains("no está disponible");
        assertThat(reintento.texto()).isEqualTo("listo");
        assertThat(interacciones.datos.get("m1").getEstado()).isEqualTo("OK");
    }

    @Test
    @DisplayName("se detiene si el modelo no deja de pedir herramientas")
    void limiteDeVueltas() {
        ModeloAgentePort sinFin = mock(ModeloAgentePort.class);
        when(sinFin.proveedor()).thenReturn("claude");
        when(sinFin.responder(any(), any(), any()))
                .thenReturn(llamada("resumen_conciliacion", Map.of("id_conciliacion", 10)));

        var respuesta = agente(sinFin).conversar(solicitud("m1", "resumen", Rol.CONTADOR));

        assertThat(respuesta.error()).isTrue();
        verify(sinFin, times(AgenteUseCaseImpl.MAXIMO_VUELTAS)).responder(any(), any(), any());
    }

    @Test
    @DisplayName("registra modelo, consumo y herramientas de cada mensaje")
    void registra() {
        agente(guion(llamada("resumen_conciliacion", Map.of("id_conciliacion", 10)), texto("ok")))
                .conversar(solicitud("m1", "resumen", Rol.CONTADOR));

        InteraccionAgente registro = interacciones.datos.get("m1");
        assertThat(registro.getModelo()).isEqualTo("modelo-prueba");
        assertThat(registro.getTokensEntrada()).isEqualTo(20);
        assertThat(registro.getHerramientas()).containsExactly("resumen_conciliacion:OK");
    }

    @Test
    @DisplayName("un cruce admite cualquier cantidad de partidas, p. ej. una nómina de 21 pagos")
    void cruceUnoContraMuchos() {
        partidas.clear();
        partidas.add(partida(100L, "BANCARIO", "2100"));
        List<Object> ids = new ArrayList<>();
        for (long i = 1; i <= 21; i++) {
            partidas.add(partida(200L + i, "CONTABLE", "100"));
            ids.add((int) (200 + i));
        }

        PropuestaAgente p = herramientas.ejecutar(new HerramientasAgente.Contexto(EMPRESA, USUARIO, Rol.CONTADOR),
                "proponer_cruce", Map.of("id_conciliacion", 10, "id_origen", 100,
                        "ids_destino", ids, "explicacion", "nómina")).propuesta();

        assertThat(p.getIdsDestino()).hasSize(21);
        assertThat(p.getDiferencia()).isEqualByComparingTo("0");
    }

    @Test
    @DisplayName("la búsqueda de coincidencias encuentra un pago del banco contra muchos registros contables")
    void buscaUnoContraMuchos() {
        partidas.clear();
        partidas.add(partida(100L, "BANCARIO", "2100"));
        for (long i = 1; i <= 21; i++) partidas.add(partida(200L + i, "CONTABLE", "100"));

        Object datos = herramientas.ejecutar(new HerramientasAgente.Contexto(EMPRESA, USUARIO, Rol.CONTADOR),
                "buscar_coincidencias", Map.of("id_conciliacion", 10)).datos();

        assertThat(datos.toString()).contains("total=1");
    }

    @Test
    @DisplayName("varios gastos bancarios se proponen juntos y se aplican con una sola confirmación")
    void variosGastosEnUnaPropuesta() {
        partidas.clear();
        List<Object> ids = new ArrayList<>();
        for (long i = 1; i <= 30; i++) {
            partidas.add(partida(i, "BANCARIO", "1000"));
            ids.add((int) i);
        }
        var contexto = new HerramientasAgente.Contexto(EMPRESA, USUARIO, Rol.CONTADOR);

        PropuestaAgente p = herramientas.ejecutar(contexto, "proponer_gastos_bancarios",
                Map.of("id_conciliacion", 10, "ids_partidas", ids, "explicacion", "comisiones")).propuesta();
        decisiones.confirmar(p.getId(), 1, EMPRESA, USUARIO);

        assertThat(p.getIdsDestino()).hasSize(29);
        verify(cierre, times(30)).cruzarPartidas(eq(10L), anyLong(), eq(List.of()), eq("GASTO_BANCARIO"));
    }

    // ── Apoyo ────────────────────────────────────────────────────────────────

    private PropuestaAgente proponer() {
        return herramientas.ejecutar(new HerramientasAgente.Contexto(EMPRESA, USUARIO, Rol.CONTADOR),
                "proponer_cruce", Map.of("id_conciliacion", 10, "id_origen", 1,
                        "ids_destino", List.of(2, 3), "explicacion", "suma exacta")).propuesta();
    }

    private void conciliacion(Long empresa, EstadoConciliacion estado) {
        when(conciliacionRepo.buscarPorId(10L)).thenReturn(Optional.of(Conciliacion.builder()
                .id(10L).empresaId(empresa).periodo("2026-10").idCuenta(1L)
                .nombreBanco("Banco Ficticio").estado(estado).build()));
    }

    private PartidaConciliatoria partida(Long id, String origen, String valor) {
        return PartidaConciliatoria.builder().id(id).idConciliacion(10L).idMovimiento(id)
                .tipoOrigen(origen).estado("PENDIENTE").fechaMovimiento(LocalDate.of(2026, 10, 5))
                .descripcionMovimiento("PAGO FICTICIO " + id).tipoMovimiento("DEBITO")
                .montoMovimiento(new BigDecimal(valor)).build();
    }

    private ModeloAgentePort simulado() {
        return new ModeloAgenteSimuladoAdapter(mapper);
    }

    private ModeloAgentePort guion(RespuestaModelo primera, RespuestaModelo segunda) {
        ModeloAgentePort modelo = mock(ModeloAgentePort.class);
        when(modelo.proveedor()).thenReturn("claude");
        when(modelo.responder(any(), any(), any())).thenReturn(primera).thenReturn(segunda);
        return modelo;
    }

    private RespuestaModelo llamada(String nombre, Map<String, Object> args) {
        return new RespuestaModelo("", List.of(new LlamadaHerramienta("t1", nombre, args)),
                List.of(Map.of("type", "tool_use")), "modelo-prueba", 10, 1);
    }

    private RespuestaModelo texto(String texto) {
        return new RespuestaModelo(texto, List.of(), List.of(), "modelo-prueba", 10, 1);
    }

    private AgenteUseCaseImpl agente(ModeloAgentePort modelo) {
        return new AgenteUseCaseImpl(modelo, herramientas, interacciones, propuestas, mapper);
    }

    private AgenteUseCase.Solicitud solicitud(String idMensaje, String mensaje, Rol rol) {
        return new AgenteUseCase.Solicitud(EMPRESA, USUARIO, rol, idMensaje, mensaje, 10L, List.of());
    }

    static class PropuestasEnMemoria implements PropuestaAgentePort {
        final Map<Long, PropuestaAgente> datos = new LinkedHashMap<>();

        public PropuestaAgente guardar(PropuestaAgente p) {
            PropuestaAgente guardada = p.withId((long) datos.size() + 1);
            datos.put(guardada.getId(), guardada);
            return guardada;
        }

        public Optional<PropuestaAgente> buscarPorId(Long id) {
            return Optional.ofNullable(datos.get(id));
        }

        public List<PropuestaAgente> buscarPorConciliacion(Long idConciliacion) {
            return datos.values().stream().filter(p -> idConciliacion.equals(p.getIdConciliacion())).toList();
        }

        public Optional<PropuestaAgente> buscarCreacionPendiente(Long empresaId, Long idUsuario, String huella) {
            return datos.values().stream().filter(p -> "PENDIENTE".equals(p.getEstado())
                    && "CREAR_CONCILIACION".equals(p.getTipo()) && empresaId.equals(p.getEmpresaId())
                    && huella.equals(p.getHuella())).findFirst();
        }

        public void asignarConciliacion(Long idPropuesta, Long idConciliacion) {
            datos.put(idPropuesta, datos.get(idPropuesta).withIdConciliacion(idConciliacion));
        }

        public boolean decidir(Long id, int version, String estado, Long idUsuario) {
            PropuestaAgente p = datos.get(id);
            if (p.getVersion() != version || !"PENDIENTE".equals(p.getEstado())) return false;
            datos.put(id, p.withEstado(estado).withVersion(version + 1));
            return true;
        }
    }

    static class InteraccionesEnMemoria implements InteraccionAgentePort {
        final Map<String, InteraccionAgente> datos = new HashMap<>();

        public Optional<InteraccionAgente> reservar(InteraccionAgente nueva) {
            if (datos.containsKey(nueva.getIdMensaje())) return Optional.empty();
            InteraccionAgente guardada = nueva.withId((long) datos.size() + 1);
            datos.put(guardada.getIdMensaje(), guardada);
            return Optional.of(guardada);
        }

        public Optional<InteraccionAgente> buscar(Long empresa, Long usuario, String idMensaje) {
            return Optional.ofNullable(datos.get(idMensaje));
        }

        public boolean reintentar(Long id) {
            return true;
        }

        public void completar(InteraccionAgente i) {
            datos.put(i.getIdMensaje(), i);
        }
    }
}
