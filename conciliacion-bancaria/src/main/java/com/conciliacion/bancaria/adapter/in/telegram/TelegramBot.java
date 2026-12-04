package com.conciliacion.bancaria.adapter.in.telegram;

import com.conciliacion.bancaria.adapter.in.telegram.TelegramCliente.Boton;
import com.conciliacion.bancaria.domain.exception.CsvValidationException;
import com.conciliacion.bancaria.domain.exception.RecursoNoEncontradoException;
import com.conciliacion.bancaria.domain.model.AdjuntoAgente;
import com.conciliacion.bancaria.domain.model.ArchivoGenerado;
import com.conciliacion.bancaria.domain.model.Conciliacion;
import com.conciliacion.bancaria.domain.model.PropuestaAgente;
import com.conciliacion.bancaria.domain.port.in.AgenteUseCase;
import com.conciliacion.bancaria.domain.port.in.ArchivoChatUseCase;
import com.conciliacion.bancaria.domain.port.in.ConciliacionUseCase;
import com.conciliacion.bancaria.domain.port.in.PropuestaAgenteUseCase;
import com.conciliacion.bancaria.domain.port.in.ReportePendientesUseCase;
import com.conciliacion.bancaria.domain.port.in.VinculacionTelegramUseCase;
import com.conciliacion.bancaria.shared.Permiso;
import com.conciliacion.bancaria.shared.Rol;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.extern.slf4j.Slf4j;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

/**
 * El chat de Telegram. No decide nada del negocio: llama a los mismos casos de uso que el chat
 * de la página y aplica los mismos permisos.
 */
@Slf4j
public class TelegramBot {

    private static final int MAXIMO_MENSAJE = 4000;
    private static final int MAXIMO_HISTORIAL = 6;
    private static final int MAXIMO_CONCILIACIONES = 20;
    private static final long MAXIMO_BYTES = 10L * 1024 * 1024;

    private static final String AYUDA = """
            Soy el asistente de conciliación. Puede:
            - Preguntar cómo va una conciliación, sus pendientes o coincidencias.
            - Pedir que cree una conciliación (cuenta y período).
            - Adjuntar el extracto o el auxiliar y decirme cuál es.
            - Pedir el PDF de pendientes.
            - Pedir propuestas y confirmarlas o rechazarlas.
            Crear, cargar y decidir dependen de su rol. Nada cambia sin su confirmación.
            /conciliaciones para elegir una.""";

    private static final String SIN_VINCULAR = """
            Su Telegram no está vinculado a un usuario de la aplicación.
            Entre a la aplicación, abra Asistente, pulse Vincular Telegram y envíeme el código.""";

    private final TelegramCliente telegram;
    private final UsuariosTelegram usuarios;
    private final AgenteUseCase agente;
    private final PropuestaAgenteUseCase propuestas;
    private final ArchivoChatUseCase archivos;
    private final ReportePendientesUseCase reportes;
    private final ConciliacionUseCase conciliaciones;
    private final VinculacionTelegramUseCase vinculacion;
    private final Map<Long, Conversacion> conversaciones = new ConcurrentHashMap<>();

    /** Lo que la pantalla guarda mientras está abierta: aquí, por chat y en memoria. */
    private static final class Conversacion {
        private final Long idUsuario;
        private Long idConciliacion;
        private final List<AgenteUseCase.Turno> historial = new ArrayList<>();
        /** Archivos recibidos que aún no se han cargado: número -> {identificador, nombre}. */
        private final Map<Integer, String[]> archivos = new java.util.LinkedHashMap<>();
        private int siguiente;
        private AgenteUseCase.Solicitud fallida;

        private Conversacion(Long idUsuario) {
            this.idUsuario = idUsuario;
        }

        private void elegir(Long id) {
            idConciliacion = id;
            historial.clear();
            fallida = null;
        }
    }

    public TelegramBot(TelegramCliente telegram, UsuariosTelegram usuarios, AgenteUseCase agente,
                       PropuestaAgenteUseCase propuestas, ArchivoChatUseCase archivos,
                       ReportePendientesUseCase reportes, ConciliacionUseCase conciliaciones,
                       VinculacionTelegramUseCase vinculacion) {
        this.telegram = telegram;
        this.usuarios = usuarios;
        this.agente = agente;
        this.propuestas = propuestas;
        this.archivos = archivos;
        this.reportes = reportes;
        this.conciliaciones = conciliaciones;
        this.vinculacion = vinculacion;
    }

    public void atender(JsonNode novedad) {
        JsonNode pulsacion = novedad.path("callback_query");
        JsonNode mensaje = pulsacion.isMissingNode() ? novedad.path("message") : pulsacion.path("message");
        // Solo conversaciones privadas: en un grupo otras personas verían los datos.
        if (!"private".equals(mensaje.path("chat").path("type").asText())) return;
        long chat = mensaje.path("chat").path("id").asLong();
        long remitente = (pulsacion.isMissingNode() ? mensaje : pulsacion).path("from").path("id").asLong();
        if (!pulsacion.isMissingNode()) {
            intentar(() -> telegram.responderBoton(pulsacion.path("id").asText()));
        }

        try {
            String texto = mensaje.path("text").asText().trim();
            String codigo = pulsacion.isMissingNode() ? codigoEn(texto) : null;
            var persona = usuarios.buscar(remitente).orElse(null);
            // Sin vincular, un texto suelto con forma de código también vale.
            if (codigo == null && persona == null && pulsacion.isMissingNode()
                    && texto.matches("[A-Za-z0-9]{10}")) {
                codigo = texto;
            }
            if (codigo != null) {
                vincular(chat, remitente, codigo);
                return;
            }
            if (persona == null) {
                conversaciones.remove(chat);
                decir(chat, SIN_VINCULAR);
                return;
            }
            // Si el chat pasa a otra cuenta, no hereda nada de la anterior.
            Long idUsuario = persona.idUsuario();
            Conversacion conversacion = conversaciones.compute(chat, (c, previa) ->
                    previa == null || !previa.idUsuario.equals(idUsuario)
                            ? new Conversacion(idUsuario) : previa);
            if (!pulsacion.isMissingNode()) {
                boton(chat, persona, conversacion, pulsacion.path("data").asText(),
                        mensaje.path("message_id").asLong());
            } else if (mensaje.has("document") || mensaje.has("photo")) {
                recibirArchivo(chat, persona, conversacion, mensaje);
            } else if (mensaje.has("text")) {
                texto(chat, persona, conversacion, mensaje);
            } else if (mensaje.has("voice") || mensaje.has("audio") || mensaje.has("video_note")) {
                decir(chat, "Por ahora no puedo escuchar mensajes de voz ni audios. "
                        + "Escríbame lo que necesita o adjunte el extracto o el auxiliar.");
            } else {
                decir(chat, "Escriba un mensaje o adjunte el extracto o el auxiliar.");
            }
        } catch (IllegalStateException | IllegalArgumentException | RecursoNoEncontradoException
                 | CsvValidationException e) {
            decir(chat, e.getMessage());
        } catch (RuntimeException e) {
            log.error("Falló el chat de Telegram: {}", e.getClass().getSimpleName(), e);
            decir(chat, "No pude completar la solicitud. Intente de nuevo.");
        }
    }

    // ── Vinculación ──────────────────────────────────────────────────────────

    /** El código que llega con el enlace (/start CÓDIGO) o con /vincular; null si no hay. */
    private static String codigoEn(String texto) {
        String[] partes = texto.split("\\s+");
        return partes.length == 2 && (partes[0].equals("/start") || partes[0].equals("/vincular"))
                ? partes[1] : null;
    }

    private void vincular(long chat, long remitente, String codigo) {
        if (!vinculacion.vincular(remitente, codigo)) {
            decir(chat, "Ese código no sirve o ya venció. Genere uno nuevo en la aplicación.");
            return;
        }
        conversaciones.remove(chat);
        var persona = usuarios.buscar(remitente).orElse(null);
        if (persona == null) {
            decir(chat, "Su usuario está inactivo o no tiene empresa.");
            return;
        }
        decir(chat, "Listo, su Telegram quedó vinculado.\n\n" + AYUDA);
        elegirConciliacion(chat, persona, conversaciones.computeIfAbsent(chat,
                c -> new Conversacion(persona.idUsuario())));
    }

    // ── Mensajes ─────────────────────────────────────────────────────────────

    private void texto(long chat, UsuariosTelegram.Persona persona, Conversacion conversacion, JsonNode mensaje) {
        String texto = mensaje.path("text").asText().trim();
        if (texto.isEmpty()) return;
        if (texto.startsWith("/start") || texto.startsWith("/ayuda")) {
            decir(chat, AYUDA);
            elegirConciliacion(chat, persona, conversacion);
            return;
        }
        if (texto.startsWith("/conciliaciones")) {
            elegirConciliacion(chat, persona, conversacion);
            return;
        }
        if (texto.length() > 2000) {
            decir(chat, "El mensaje es demasiado largo (máximo 2000 caracteres).");
            return;
        }
        // El mismo mensaje entregado dos veces tiene el mismo identificador y no se repite.
        var solicitud = new AgenteUseCase.Solicitud(persona.empresaId(), persona.idUsuario(), persona.rol(),
                "tg-" + chat + "-" + mensaje.path("message_id").asLong(), texto,
                conversacion.idConciliacion, List.copyOf(conversacion.historial), persona.permisos());
        preguntar(chat, persona, conversacion, solicitud);
    }

    private void preguntar(long chat, UsuariosTelegram.Persona persona, Conversacion conversacion,
                           AgenteUseCase.Solicitud solicitud) {
        decir(chat, "Consultando...");
        var respuesta = agente.conversar(solicitud);
        conversacion.fallida = respuesta.error() ? solicitud : null;
        decir(chat, respuesta.texto(), respuesta.error()
                ? List.of(List.of(new Boton("Reintentar", "reintentar"))) : List.of());
        recordar(conversacion, "usuario", solicitud.mensaje());
        recordar(conversacion, "asistente", respuesta.texto());
        respuesta.propuestas().forEach(p -> mostrar(chat, persona, p));
        respuesta.adjuntos().forEach(a -> entregar(chat, persona, a));
    }

    private void mostrar(long chat, UsuariosTelegram.Persona persona, PropuestaAgente p) {
        StringBuilder texto = new StringBuilder(titulo(p)).append(" · ").append(estado(p.getEstado()))
                .append("\n").append(p.getResumen());
        if (p.getExplicacion() != null && !p.getExplicacion().isBlank()) {
            texto.append("\n").append(p.getExplicacion());
        }
        if (p.getDiferencia() != null && p.getDiferencia().signum() != 0) {
            texto.append("\nLos valores no coinciden: quedará una diferencia de $")
                    .append(NumberFormat.getNumberInstance(Locale.forLanguageTag("es-CO"))
                            .format(p.getDiferencia().abs()))
                    .append(" como nueva partida pendiente.");
        }
        if (PropuestaAgente.GASTO_BANCARIO.equals(p.getTipo()) && PropuestaAgente.PENDIENTE.equals(p.getEstado())) {
            texto.append("\nAl confirmar, la descripción se recordará como gasto bancario de esta cuenta.");
        }
        boolean decide = PropuestaAgente.PENDIENTE.equals(p.getEstado()) && puedeDecidir(persona, p);
        String clave = p.getId() + ":" + p.getVersion();
        decir(chat, texto.toString(), decide
                ? List.of(List.of(new Boton("Confirmar", "confirmar:" + clave),
                        new Boton("Rechazar", "rechazar:" + clave)))
                : List.of());
    }

    private void entregar(long chat, UsuariosTelegram.Persona persona, AdjuntoAgente adjunto) {
        ArchivoGenerado archivo = reportes.generar(adjunto.idConciliacion(), persona.empresaId(), adjunto.filtros());
        telegram.enviarDocumento(chat, archivo.nombre(), archivo.contenido());
    }

    // ── Archivos ─────────────────────────────────────────────────────────────

    private void recibirArchivo(long chat, UsuariosTelegram.Persona persona, Conversacion conversacion,
                                JsonNode mensaje) {
        if (!puedeCargar(persona)) {
            decir(chat, "No tiene permiso para cargar archivos desde el chat.");
            return;
        }
        // De una foto llegan varios tamaños; el último es el mayor.
        JsonNode archivo = mensaje.has("document") ? mensaje.path("document")
                : mensaje.path("photo").path(mensaje.path("photo").size() - 1);
        if (archivo.path("file_size").asLong() > MAXIMO_BYTES) {
            decir(chat, "El archivo supera los 10 MB.");
            return;
        }
        String nombre = archivo.path("file_name").asText("");
        if (nombre.isBlank()) nombre = mensaje.has("photo") ? "foto" : "archivo";
        int numero = ++conversacion.siguiente;
        conversacion.archivos.put(numero, new String[]{archivo.path("file_id").asText(), nombre});
        if (conversacion.idConciliacion == null) {
            decir(chat, "Recibí «" + nombre + "». Primero elija la conciliación.");
            elegirConciliacion(chat, persona, conversacion);
            return;
        }
        preguntarTipo(chat, persona, conversacion, numero);
    }

    private void preguntarPendientes(long chat, UsuariosTelegram.Persona persona, Conversacion conversacion) {
        for (Integer numero : List.copyOf(conversacion.archivos.keySet())) {
            preguntarTipo(chat, persona, conversacion, numero);
        }
    }

    private void preguntarTipo(long chat, UsuariosTelegram.Persona persona, Conversacion conversacion,
                               int numero) {
        String[] archivo = conversacion.archivos.get(numero);
        if (archivo == null) return;
        Conciliacion c = propia(persona, conversacion.idConciliacion);
        decir(chat, "¿«" + archivo[1] + "» es el extracto o el auxiliar? Se cargará en " + describir(c) + ".",
                List.of(List.of(new Boton("Es el extracto", "archivo:EXTRACTO:" + c.getId() + ":" + numero),
                        new Boton("Es el auxiliar", "archivo:AUXILIAR:" + c.getId() + ":" + numero))));
    }

    private void cargar(long chat, UsuariosTelegram.Persona persona, Conversacion conversacion,
                        ArchivoChatUseCase.Tipo tipo, Long idConciliacion, int numero) {
        String[] pendiente = conversacion.archivos.get(numero);
        if (pendiente == null) {
            decir(chat, "Ya no tengo ese archivo. Adjúntelo de nuevo.");
            return;
        }
        if (!Objects.equals(idConciliacion, conversacion.idConciliacion)) {
            decir(chat, "Cambió la conciliación elegida.");
            preguntarTipo(chat, persona, conversacion, numero);
            return;
        }
        conversacion.archivos.remove(numero);
        decir(chat, "Leyendo «" + pendiente[1] + "». Puede tardar un par de minutos...");
        var resultado = archivos.cargar(archivosDe(persona), idConciliacion, tipo, telegram.descargar(pendiente[0]));
        informar(chat, conversacion, "Adjunté el " + tipo.name().toLowerCase(Locale.ROOT) + " (" + pendiente[1] + ").",
                resultado);
    }

    private void informar(long chat, Conversacion conversacion, String accion,
                          ArchivoChatUseCase.Resultado resultado) {
        recordar(conversacion, "usuario", accion);
        recordar(conversacion, "asistente", resultado.texto());
        decir(chat, resultado.texto(), resultado.token() == null ? List.of()
                : List.of(List.of(new Boton("Confirmar carga", "cargar:" + resultado.token()),
                        new Boton("Descartar", "descartar:" + resultado.token()))));
    }

    // ── Botones ──────────────────────────────────────────────────────────────

    private void boton(long chat, UsuariosTelegram.Persona persona, Conversacion conversacion, String dato,
                       long idMensaje) {
        String[] partes = dato.split(":");
        // Los botones usados se retiran para no repetir la acción.
        if (!"elegir".equals(partes[0])) intentar(() -> telegram.quitarBotones(chat, idMensaje));
        switch (partes[0]) {
            case "elegir" -> {
                Conciliacion c = propia(persona, Long.valueOf(partes[1]));
                conversacion.elegir(c.getId());
                decir(chat, "Conciliación elegida: " + describir(c));
                if (puedeCargar(persona)) preguntarPendientes(chat, persona, conversacion);
            }
            case "reintentar" -> {
                if (conversacion.fallida != null) preguntar(chat, persona, conversacion, conversacion.fallida);
            }
            case "confirmar", "rechazar" -> decidir(chat, persona, conversacion, partes);
            case "archivo" -> cargar(chat, persona, conversacion,
                    ArchivoChatUseCase.Tipo.valueOf(partes[1]), Long.valueOf(partes[2]),
                    Integer.parseInt(partes[3]));
            case "cargar" -> {
                decir(chat, "Cargando...");
                informar(chat, conversacion, "Confirmé la carga.",
                        archivos.confirmar(archivosDe(persona), partes[1]));
            }
            case "descartar" -> {
                archivos.descartar(archivosDe(persona), partes[1]);
                decir(chat, "Lectura descartada. No se cargó nada.");
            }
            default -> decir(chat, "Ese botón ya no sirve.");
        }
    }

    private void decidir(long chat, UsuariosTelegram.Persona persona, Conversacion conversacion, String[] partes) {
        // El mismo permiso que exige la página para confirmar o rechazar.
        if (!persona.permisos().contains(Permiso.APROBAR_CONCILIACION)
                && !persona.permisos().contains(Permiso.CREAR_CONCILIACION)) {
            decir(chat, "No tiene permiso para decidir propuestas.");
            return;
        }
        Long id = Long.valueOf(partes[1]);
        int version = Integer.parseInt(partes[2]);
        PropuestaAgente p;
        try {
            p = "confirmar".equals(partes[0])
                    ? propuestas.confirmar(id, version, persona.empresaId(), persona.idUsuario(), persona.permisos())
                    : propuestas.rechazar(id, version, persona.empresaId(), persona.idUsuario(), persona.permisos());
        } catch (IllegalStateException e) {
            decir(chat, e.getMessage());
            return;
        }
        String texto = titulo(p) + ": " + switch (p.getEstado()) {
            case PropuestaAgente.APLICADA -> "propuesta aplicada.";
            case PropuestaAgente.OBSOLETA -> "los datos cambiaron, la propuesta no se aplicó.";
            default -> "propuesta rechazada.";
        };
        decir(chat, texto);
        if (PropuestaAgente.CREAR_CONCILIACION.equals(p.getTipo())
                && PropuestaAgente.APLICADA.equals(p.getEstado())) {
            conversacion.idConciliacion = p.getIdConciliacion();
            decir(chat, "Quedó elegida. Adjunte el extracto y el auxiliar.");
            preguntarPendientes(chat, persona, conversacion);
        }
    }

    // ── Apoyo ────────────────────────────────────────────────────────────────

    private void elegirConciliacion(long chat, UsuariosTelegram.Persona persona, Conversacion conversacion) {
        List<List<Boton>> botones = conciliaciones.listarPorEmpresa(persona.empresaId()).stream()
                .filter(c -> !"ANULADA".equals(c.getEstado().name()))
                .sorted((a, b) -> b.getPeriodo().compareTo(a.getPeriodo()))
                .limit(MAXIMO_CONCILIACIONES)
                .map(c -> List.of(new Boton(describir(c), "elegir:" + c.getId())))
                .toList();
        decir(chat, botones.isEmpty()
                ? "Todavía no hay conciliaciones. Pídame que cree una."
                : "Elija una conciliación:", botones);
    }

    private Conciliacion propia(UsuariosTelegram.Persona persona, Long id) {
        Conciliacion c = conciliaciones.obtenerPorId(id);
        if (!Objects.equals(c.getEmpresaId(), persona.empresaId())) {
            throw new RecursoNoEncontradoException("Conciliación no encontrada: " + id);
        }
        return c;
    }

    private static String describir(Conciliacion c) {
        String estado = switch (c.getEstado().name()) {
            case "BORRADOR" -> "Borrador";
            case "EN_REVISION" -> "En revisión";
            case "CERRADA" -> "Cerrada";
            default -> c.getEstado().name();
        };
        return c.getPeriodo() + " — " + c.getNombreBanco() + " " + c.getNumeroCuenta() + " (" + estado + ")";
    }

    private static boolean puedeCargar(UsuariosTelegram.Persona persona) {
        return persona.permisos().contains(Permiso.CARGAR_ARCHIVOS);
    }

    /** Crear conciliaciones exige CREAR_CONCILIACION; el resto de propuestas, APROBAR_CONCILIACION. */
    private static boolean puedeDecidir(UsuariosTelegram.Persona persona, PropuestaAgente p) {
        return persona.permisos().contains(PropuestaAgente.CREAR_CONCILIACION.equals(p.getTipo())
                ? Permiso.CREAR_CONCILIACION : Permiso.APROBAR_CONCILIACION);
    }

    private static ArchivoChatUseCase.Persona archivosDe(UsuariosTelegram.Persona p) {
        return new ArchivoChatUseCase.Persona(p.empresaId(), p.idUsuario(), p.rol(), p.permisos());
    }

    private static String titulo(PropuestaAgente p) {
        return switch (p.getTipo()) {
            case PropuestaAgente.CRUZAR -> "Cruzar partidas";
            case PropuestaAgente.GASTO_BANCARIO -> "Marcar como gasto bancario";
            case PropuestaAgente.CREAR_CONCILIACION -> "Crear conciliación";
            default -> "Dejar para " + p.getPeriodoDestino();
        };
    }

    private static String estado(String estado) {
        return switch (estado) {
            case PropuestaAgente.PENDIENTE -> "Por confirmar";
            case PropuestaAgente.APLICADA -> "Aplicada";
            case PropuestaAgente.RECHAZADA -> "Rechazada";
            default -> "Desactualizada";
        };
    }

    private static void recordar(Conversacion conversacion, String rol, String texto) {
        conversacion.historial.add(new AgenteUseCase.Turno(rol, texto));
        while (conversacion.historial.size() > MAXIMO_HISTORIAL) {
            conversacion.historial.remove(0);
        }
    }

    private void decir(long chat, String texto) {
        decir(chat, texto, List.of());
    }

    /** Telegram limita el largo: se reparte en varios mensajes y los botones van en el último. */
    private void decir(long chat, String texto, List<List<Boton>> botones) {
        String resto = texto;
        while (resto.length() > MAXIMO_MENSAJE) {
            int corte = resto.lastIndexOf('\n', MAXIMO_MENSAJE);
            if (corte <= 0) corte = MAXIMO_MENSAJE;
            telegram.enviar(chat, resto.substring(0, corte), List.of());
            resto = resto.substring(corte).stripLeading();
        }
        telegram.enviar(chat, resto, botones);
    }

    /** Detalles de presentación que no deben detener la acción. */
    private void intentar(Runnable accion) {
        try {
            accion.run();
        } catch (RuntimeException e) {
            log.warn("Telegram: {}", e.getMessage());
        }
    }
}
