package com.conciliacion.bancaria.adapter.out.ia;

import com.conciliacion.bancaria.domain.exception.CsvValidationException;
import com.conciliacion.bancaria.domain.model.HerramientaAgente;
import com.conciliacion.bancaria.domain.model.LlamadaHerramienta;
import com.conciliacion.bancaria.domain.model.RespuestaModelo;
import com.conciliacion.bancaria.domain.port.out.ModeloAgentePort;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** El modelo del agente en la API de Claude. Solo traduce: no ejecuta nada. */
public class ClaudeModeloAgenteAdapter implements ModeloAgentePort {

    private static final int MAXIMO_TOKENS = 16000;

    private final ClaudeCliente cliente;
    private final ObjectMapper objectMapper;
    private final String modelo;

    public ClaudeModeloAgenteAdapter(RestClient restClient, ObjectMapper objectMapper,
                                     String apiKey, String modelo) {
        this.cliente = new ClaudeCliente(restClient, objectMapper, apiKey);
        this.objectMapper = objectMapper;
        this.modelo = modelo;
    }

    @Override
    public RespuestaModelo responder(String instrucciones, List<Map<String, Object>> mensajes,
                                     List<HerramientaAgente> herramientas) {
        List<Map<String, Object>> definiciones = herramientas.stream()
                .map(h -> Map.<String, Object>of("name", h.nombre(), "description", h.descripcion(),
                        "input_schema", h.esquema()))
                .toList();
        JsonNode respuesta = cliente.conversar(Map.of(
                "model", modelo,
                "max_tokens", MAXIMO_TOKENS,
                "system", instrucciones,
                "tools", definiciones,
                "messages", mensajes));

        String motivo = respuesta.path("stop_reason").asText();
        if ("max_tokens".equals(motivo)) {
            throw new CsvValidationException("La respuesta quedó incompleta. Pida algo más concreto");
        }
        if (!"end_turn".equals(motivo) && !"tool_use".equals(motivo)) {
            throw new CsvValidationException("El servicio de IA no pudo responder esta solicitud");
        }

        StringBuilder texto = new StringBuilder();
        List<LlamadaHerramienta> llamadas = new ArrayList<>();
        List<Map<String, Object>> contenido = new ArrayList<>();
        for (JsonNode bloque : respuesta.path("content")) {
            contenido.add(objectMapper.convertValue(bloque, new TypeReference<Map<String, Object>>() { }));
            String tipo = bloque.path("type").asText();
            if ("text".equals(tipo)) {
                texto.append(bloque.path("text").asText());
            } else if ("tool_use".equals(tipo)) {
                llamadas.add(new LlamadaHerramienta(bloque.path("id").asText(), bloque.path("name").asText(),
                        objectMapper.convertValue(bloque.path("input"),
                                new TypeReference<Map<String, Object>>() { })));
            }
        }
        return new RespuestaModelo(texto.toString(), llamadas, contenido, modelo,
                respuesta.path("usage").path("input_tokens").asLong(),
                respuesta.path("usage").path("output_tokens").asLong());
    }

    @Override
    public String proveedor() {
        return "claude";
    }
}
