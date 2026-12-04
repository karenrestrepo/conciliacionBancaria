package com.conciliacion.bancaria.adapter.in.telegram;

import com.conciliacion.bancaria.domain.model.*;
import com.conciliacion.bancaria.domain.port.in.*;
import com.conciliacion.bancaria.shared.EstadoConciliacion;
import com.conciliacion.bancaria.shared.Rol;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

@DisplayName("Chat de Telegram")
class TelegramBotTest {

    private static final long CHAT = 500L;
    private static final long CONTADORA = 500L;
    private static final long FINANZAS = 600L;

    private final TelegramFalso telegram = new TelegramFalso();
    private final AgenteUseCase agente = mock(AgenteUseCase.class);
    private final PropuestaAgenteUseCase propuestas = mock(PropuestaAgenteUseCase.class);
    private final ArchivoChatUseCase archivos = mock(ArchivoChatUseCase.class);
    private final ReportePendientesUseCase reportes = mock(ReportePendientesUseCase.class);
    private final ConciliacionUseCase conciliaciones = mock(ConciliacionUseCase.class);
    private final UsuariosTelegram usuarios = id -> id == CONTADORA
            ? Optional.of(new UsuariosTelegram.Persona(7L, 3L, Rol.CONTADOR))
            : id == FINANZAS ? Optional.of(new UsuariosTelegram.Persona(7L, 4L, Rol.FINANZAS))
            : Optional.empty();
    private final VinculacionTelegramUseCase vinculacion = mock(VinculacionTelegramUseCase.class);
    private final TelegramBot bot = new TelegramBot(telegram, usuarios, agente, propuestas, archivos,
            reportes, conciliaciones, vinculacion);

    @Test
    @DisplayName("quien no está vinculado no consulta nada y recibe las instrucciones")
    void desconocido() {
        bot.atender(mensaje(1, 999L, 999L, "private", "¿Cómo va?"));

        assertThat(telegram.textos()).hasSize(1);
        assertThat(telegram.textos().get(0)).contains("no está vinculado", "Vincular Telegram");
        verifyNoInteractions(agente, conciliaciones);
    }

    @Test
    @DisplayName("en un grupo no responde")
    void grupo() {
        bot.atender(mensaje(1, -100L, CONTADORA, "group", "¿Cómo va?"));

        assertThat(telegram.enviados).isEmpty();
        verifyNoInteractions(agente);
    }

    @Test
    @DisplayName("usa el mismo agente de la página, con la conciliación elegida y el mensaje identificado")
    void consulta() {
        conciliacion(7L);
        responde("Hay 2 pendientes", List.of(), List.of());
        bot.atender(boton(CONTADORA, "elegir:10"));

        bot.atender(mensaje(8, CHAT, CONTADORA, "private", "¿Qué falta?"));

        var solicitud = ArgumentCaptor.forClass(AgenteUseCase.Solicitud.class);
        verify(agente).conversar(solicitud.capture());
        assertThat(solicitud.getValue().idMensaje()).isEqualTo("tg-500-8");
        assertThat(solicitud.getValue().idConciliacion()).isEqualTo(10L);
        assertThat(solicitud.getValue().empresaId()).isEqualTo(7L);
        assertThat(solicitud.getValue().rol()).isEqualTo(Rol.CONTADOR);
        assertThat(telegram.textos()).contains("Hay 2 pendientes");
    }

    @Test
    @DisplayName("no deja elegir una conciliación de otra empresa")
    void conciliacionAjena() {
        conciliacion(99L);
        responde("ok", List.of(), List.of());

        bot.atender(boton(CONTADORA, "elegir:10"));
        bot.atender(mensaje(2, CHAT, CONTADORA, "private", "hola"));

        var solicitud = ArgumentCaptor.forClass(AgenteUseCase.Solicitud.class);
        verify(agente).conversar(solicitud.capture());
        assertThat(solicitud.getValue().idConciliacion()).isNull();
    }

    @Test
    @DisplayName("la propuesta llega con botones y nada se aplica hasta pulsarlos")
    void propuestaConBotones() {
        responde("Guardé la propuesta", List.of(propuesta("PENDIENTE", 1)), List.of());
        when(propuestas.confirmar(eq(4L), eq(1), eq(7L), eq(3L), any())).thenReturn(propuesta("APLICADA", 2));

        bot.atender(mensaje(1, CHAT, CONTADORA, "private", "Proponme un cruce"));

        assertThat(telegram.datos()).containsExactly("confirmar:4:1", "rechazar:4:1");
        verifyNoInteractions(propuestas);

        bot.atender(boton(CONTADORA, "confirmar:4:1"));

        verify(propuestas).confirmar(eq(4L), eq(1), eq(7L), eq(3L), any());
        assertThat(telegram.textos()).anyMatch(t -> t.contains("propuesta aplicada"));
    }

    @Test
    @DisplayName("finanzas no ve botones de decisión ni puede decidir forzándolos")
    void sinPermiso() {
        responde("Hay una propuesta", List.of(propuesta("PENDIENTE", 1)), List.of());

        bot.atender(mensaje(1, FINANZAS, FINANZAS, "private", "propuestas"));
        bot.atender(boton(FINANZAS, "confirmar:4:1"));

        assertThat(telegram.datos()).isEmpty();
        verifyNoInteractions(propuestas);
    }

    @Test
    @DisplayName("el archivo se carga solo después de decir cuál es")
    void archivo() {
        conciliacion(7L);
        when(archivos.cargar(any(), any(), any(), any())).thenReturn(new ArchivoChatUseCase.Resultado(
                ArchivoChatUseCase.Estado.REQUIERE_CONFIRMACION, "Revise la lectura", "abc"));
        bot.atender(boton(CONTADORA, "elegir:10"));

        bot.atender(documento(2, CONTADORA));

        assertThat(telegram.datos()).contains("archivo:EXTRACTO:10:1", "archivo:AUXILIAR:10:1");
        verifyNoInteractions(archivos);

        bot.atender(boton(CONTADORA, "archivo:EXTRACTO:10:1"));

        verify(archivos).cargar(new ArchivoChatUseCase.Persona(7L, 3L, Rol.CONTADOR), 10L,
                ArchivoChatUseCase.Tipo.EXTRACTO, new byte[]{9});
        assertThat(telegram.datos()).contains("cargar:abc", "descartar:abc");
    }

    @Test
    @DisplayName("dos archivos a la vez: cada uno se pregunta con su nombre y se carga el que se indica")
    void dosArchivos() {
        conciliacion(7L);
        when(archivos.cargar(any(), any(), any(), any())).thenReturn(new ArchivoChatUseCase.Resultado(
                ArchivoChatUseCase.Estado.CARGADO, "Listo", null));
        bot.atender(boton(CONTADORA, "elegir:10"));

        bot.atender(documento(2, CONTADORA));
        bot.atender(json("""
                {"update_id": 3, "message": {"message_id": 3, "chat": {"id": 500, "type": "private"},
                 "from": {"id": 500}, "document": {"file_id": "f2", "file_name": "auxiliar.txt", "file_size": 10}}}"""));

        assertThat(telegram.textos()).anyMatch(x -> x.contains("«extracto.pdf»"))
                .anyMatch(x -> x.contains("«auxiliar.txt»"));
        assertThat(telegram.datos()).contains("archivo:AUXILIAR:10:2");
        bot.atender(boton(CONTADORA, "archivo:AUXILIAR:10:2"));
        verify(archivos).cargar(any(), eq(10L), eq(ArchivoChatUseCase.Tipo.AUXILIAR), any());
    }

    @Test
    @DisplayName("envía el mismo PDF que genera la aplicación")
    void pdf() {
        var filtros = new FiltrosReporte(null, null, false);
        responde("Aquí está", List.of(), List.of(new AdjuntoAgente(
                AdjuntoAgente.PDF_PENDIENTES, 10L, "reporte.pdf", filtros)));
        when(reportes.generar(10L, 7L, filtros)).thenReturn(new ArchivoGenerado("reporte.pdf", new byte[]{1}));

        bot.atender(mensaje(1, CHAT, CONTADORA, "private", "pdf"));

        assertThat(telegram.documentos).containsExactly("reporte.pdf");
    }

    @Test
    @DisplayName("si falla la herramienta, avisa sin detalles internos")
    void falla() {
        when(agente.conversar(any())).thenThrow(new RuntimeException("clave secreta"));

        bot.atender(mensaje(1, CHAT, CONTADORA, "private", "hola"));

        List<String> textos = telegram.textos();
        assertThat(textos.get(textos.size() - 1)).contains("No pude completar").doesNotContain("secreta");
    }

    @Test
    @DisplayName("un mensaje que falla no se vuelve a pedir ni detiene los siguientes")
    void escucha() {
        TelegramCliente cliente = mock(TelegramCliente.class);
        var otro = mock(UsuariosTelegram.class);
        when(otro.buscar(999L)).thenReturn(Optional.empty());
        when(cliente.novedades(0)).thenReturn(new ObjectMapper().createArrayNode()
                .add(mensaje(1, 999L, 999L, "private", "a")).add(mensaje(2, 999L, 999L, "private", "b")));
        when(cliente.novedades(3)).thenReturn(new ObjectMapper().createArrayNode());
        doThrow(new IllegalStateException("sin red")).when(cliente).enviar(anyLong(), any(), any());
        var escucha = new TelegramEscucha(cliente, new TelegramBot(cliente, otro, agente, propuestas, archivos,
                reportes, conciliaciones, vinculacion));

        escucha.ciclo();
        escucha.ciclo();

        verify(otro, times(2)).buscar(999L);
        verify(cliente).novedades(3);
    }

    @Test
    @DisplayName("el enlace con el código llega a la vinculación y no al agente")
    void vinculaConEnlace() {
        when(vinculacion.vincular(999L, "ABCDEFGH23")).thenReturn(false);

        bot.atender(mensaje(1, 999L, 999L, "private", "/start ABCDEFGH23"));

        verify(vinculacion).vincular(999L, "ABCDEFGH23");
        assertThat(telegram.textos().get(0)).contains("no sirve o ya venció");
        verifyNoInteractions(agente, conciliaciones);
    }

    // ── Apoyo ────────────────────────────────────────────────────────────────

    private void conciliacion(long empresa) {
        when(conciliaciones.obtenerPorId(10L)).thenReturn(Conciliacion.builder().id(10L).empresaId(empresa)
                .periodo("2026-11").nombreBanco("Banco Ficticio").numeroCuenta("000123")
                .estado(EstadoConciliacion.EN_REVISION).build());
    }

    private void responde(String texto, List<PropuestaAgente> lista, List<AdjuntoAgente> adjuntos) {
        when(agente.conversar(any())).thenReturn(
                new AgenteUseCase.Respuesta(texto, false, false, lista, List.of(), adjuntos));
    }

    private PropuestaAgente propuesta(String estado, int version) {
        return PropuestaAgente.builder().id(4L).tipo("CRUZAR").resumen("#1 ficticio")
                .estado(estado).version(version).build();
    }

    private JsonNode mensaje(int id, long chat, long remitente, String tipo, String texto) {
        return json("""
                {"update_id": %d, "message": {"message_id": %d, "chat": {"id": %d, "type": "%s"},
                 "from": {"id": %d}, "text": "%s"}}""".formatted(id, id, chat, tipo, remitente, texto));
    }

    private JsonNode documento(int id, long remitente) {
        return json("""
                {"update_id": %d, "message": {"message_id": %d, "chat": {"id": %d, "type": "private"},
                 "from": {"id": %d}, "document": {"file_id": "f1", "file_name": "extracto.pdf", "file_size": 10}}}"""
                .formatted(id, id, remitente, remitente));
    }

    private JsonNode boton(long remitente, String dato) {
        return json("""
                {"update_id": 90, "callback_query": {"id": "q", "data": "%s", "from": {"id": %d},
                 "message": {"message_id": 70, "chat": {"id": %d, "type": "private"}}}}"""
                .formatted(dato, remitente, remitente));
    }

    private static JsonNode json(String texto) {
        try {
            return new ObjectMapper().readTree(texto);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private record Enviado(String texto, List<List<TelegramCliente.Boton>> botones) {}

    private static final class TelegramFalso implements TelegramCliente {
        private final List<Enviado> enviados = new ArrayList<>();
        private final List<String> documentos = new ArrayList<>();

        List<String> textos() {
            return enviados.stream().map(Enviado::texto).toList();
        }

        List<String> datos() {
            return enviados.stream().flatMap(e -> e.botones().stream()).flatMap(List::stream)
                    .map(Boton::dato).toList();
        }

        public JsonNode novedades(long desde) {
            throw new UnsupportedOperationException();
        }

        public void enviar(long chat, String texto, List<List<Boton>> botones) {
            enviados.add(new Enviado(texto, botones));
        }

        public void responderBoton(String idPulsacion) {
        }

        public void quitarBotones(long chat, long idMensaje) {
        }

        public void enviarDocumento(long chat, String nombre, byte[] contenido) {
            documentos.add(nombre);
        }

        public byte[] descargar(String idArchivo) {
            return new byte[]{9};
        }

        public String nombreUsuario() {
            return "bot_ficticio";
        }
    }
}
