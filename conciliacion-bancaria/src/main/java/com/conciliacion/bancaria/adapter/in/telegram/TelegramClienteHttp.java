package com.conciliacion.bancaria.adapter.in.telegram;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Cliente HTTP. El token va dentro de la dirección, así que ningún error de aquí se propaga con
 * su mensaje original: podría terminar escrito en un registro.
 */
public class TelegramClienteHttp implements TelegramCliente {

    static final int ESPERA_SEGUNDOS = 30;

    private final RestClient http;
    private final String token;
    private volatile String nombreUsuario;

    public TelegramClienteHttp(String url, String token) {
        var fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(10_000);
        fabrica.setReadTimeout((ESPERA_SEGUNDOS + 15) * 1000);
        this.http = RestClient.builder().baseUrl(url).requestFactory(fabrica).build();
        this.token = token;
    }

    @Override
    public JsonNode novedades(long desde) {
        return llamar("getUpdates", Map.of("offset", desde, "timeout", ESPERA_SEGUNDOS,
                "allowed_updates", List.of("message", "callback_query")));
    }

    @Override
    public void enviar(long chat, String texto, List<List<Boton>> botones) {
        Map<String, Object> cuerpo = new LinkedHashMap<>();
        cuerpo.put("chat_id", chat);
        cuerpo.put("text", texto);
        if (!botones.isEmpty()) {
            cuerpo.put("reply_markup", Map.of("inline_keyboard", botones.stream()
                    .map(fila -> fila.stream()
                            .map(b -> Map.of("text", b.texto(), "callback_data", b.dato()))
                            .toList())
                    .toList()));
        }
        llamar("sendMessage", cuerpo);
    }

    @Override
    public void responderBoton(String idPulsacion) {
        llamar("answerCallbackQuery", Map.of("callback_query_id", idPulsacion));
    }

    @Override
    public void quitarBotones(long chat, long idMensaje) {
        llamar("editMessageReplyMarkup", Map.of("chat_id", chat, "message_id", idMensaje,
                "reply_markup", Map.of("inline_keyboard", List.of())));
    }

    @Override
    public void enviarDocumento(long chat, String nombre, byte[] contenido) {
        var partes = new LinkedMultiValueMap<String, Object>();
        partes.add("chat_id", String.valueOf(chat));
        partes.add("document", new ByteArrayResource(contenido) {
            @Override
            public String getFilename() {
                return nombre;
            }
        });
        try {
            http.post().uri("/bot" + token + "/sendDocument")
                    .contentType(MediaType.MULTIPART_FORM_DATA)
                    .body(partes).retrieve().toBodilessEntity();
        } catch (RestClientException e) {
            throw fallo("sendDocument", e);
        }
    }

    @Override
    public byte[] descargar(String idArchivo) {
        String ruta = llamar("getFile", Map.of("file_id", idArchivo)).path("file_path").asText();
        if (ruta.isBlank()) throw new IllegalStateException("Telegram no entregó el archivo");
        try {
            // La ruta trae carpetas: se agrega sin codificar las barras.
            return http.get().uri(builder -> builder.path("/file/bot" + token + "/" + ruta).build())
                    .retrieve().body(byte[].class);
        } catch (RestClientException e) {
            throw fallo("descarga", e);
        }
    }

    @Override
    public String nombreUsuario() {
        if (nombreUsuario == null) {
            nombreUsuario = llamar("getMe", Map.of()).path("username").asText();
        }
        return nombreUsuario;
    }

    private JsonNode llamar(String metodo, Map<String, Object> cuerpo) {
        try {
            JsonNode respuesta = http.post().uri("/bot" + token + "/" + metodo)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(cuerpo).retrieve().body(JsonNode.class);
            if (respuesta == null || !respuesta.path("ok").asBoolean()) {
                throw new IllegalStateException("Telegram rechazó " + metodo);
            }
            return respuesta.path("result");
        } catch (RestClientException e) {
            throw fallo(metodo, e);
        }
    }

    private IllegalStateException fallo(String metodo, RestClientException e) {
        return new IllegalStateException("Falló la llamada a Telegram (" + metodo + "): "
                + e.getClass().getSimpleName());
    }
}
