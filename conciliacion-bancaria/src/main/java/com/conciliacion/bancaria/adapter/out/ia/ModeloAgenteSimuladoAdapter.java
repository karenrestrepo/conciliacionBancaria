package com.conciliacion.bancaria.adapter.out.ia;

import com.conciliacion.bancaria.domain.model.HerramientaAgente;
import com.conciliacion.bancaria.domain.model.LlamadaHerramienta;
import com.conciliacion.bancaria.domain.model.RespuestaModelo;
import com.conciliacion.bancaria.domain.port.out.ModeloAgentePort;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Sin costo y sin IA: elige la herramienta por palabras clave y redacta con los datos que
 * devuelve. Sirve para probar el recorrido completo; las respuestas se marcan como simuladas.
 */
public class ModeloAgenteSimuladoAdapter implements ModeloAgentePort {

    private static final String MARCA = "[Modo simulado] ";
    private static final Pattern CONCILIACION = Pattern.compile("id_conciliacion=(\\d+)");

    private static final List<String> MESES = List.of("enero", "febrero", "marzo", "abril", "mayo", "junio",
            "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre");

    private final ObjectMapper objectMapper;

    public ModeloAgenteSimuladoAdapter(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public RespuestaModelo responder(String instrucciones, List<Map<String, Object>> mensajes,
                                     List<HerramientaAgente> herramientas) {
        Matcher elegida = CONCILIACION.matcher(instrucciones);
        Long id = elegida.find() ? Long.valueOf(elegida.group(1)) : null;
        Object ultimo = mensajes.get(mensajes.size() - 1).get("content");
        String pedido = sinTildes(ultimaPregunta(mensajes));
        boolean quiereProponer = pedido.contains("propon") || pedido.contains("cruza");

        boolean quiereCrear = pedido.contains("crea") && pedido.contains("concilia");

        if (ultimo instanceof String) {
            if (quiereCrear) return llamar("listar_cuentas", Map.of());
            if (id != null && (pedido.contains("pdf") || pedido.contains("reporte"))) {
                return llamar("generar_pdf_pendientes", Map.of("id_conciliacion", id));
            }
            if (id == null) return llamar("listar_conciliaciones", Map.of());
            if (!quiereProponer && (pedido.contains("propuesta") || pedido.contains("aprob"))) {
                return llamar("listar_propuestas", Map.of("id_conciliacion", id));
            }
            if (quiereProponer || pedido.contains("coincid") || pedido.contains("cruce")) {
                return llamar("buscar_coincidencias", Map.of("id_conciliacion", id));
            }
            if (pedido.contains("pendiente") || pedido.contains("falta")) {
                return llamar("listar_pendientes", Map.of("id_conciliacion", id));
            }
            return llamar("resumen_conciliacion", Map.of("id_conciliacion", id));
        }

        List<?> resultados = (List<?>) ultimo;
        Map<?, ?> resultado = (Map<?, ?>) resultados.get(resultados.size() - 1);
        String contenido = String.valueOf(resultado.get("content"));
        if (Boolean.TRUE.equals(resultado.get("is_error"))) {
            return decir("No pude completar la consulta: " + contenido);
        }
        JsonNode datos = leer(contenido);

        if (datos.has("id_propuesta")) {
            return decir("Guardé la propuesta " + datos.path("id_propuesta").asText()
                    + ". Revísela: no se aplica hasta que usted la confirme.");
        }
        if (datos.has("archivo")) {
            return decir("Aquí está el PDF de pendientes: " + datos.path("archivo").asText());
        }
        if (datos.has("cuentas")) {
            return crearConciliacion(datos.path("cuentas"), pedido, herramientas);
        }
        if (datos.has("propuestas")) {
            JsonNode lista = datos.path("propuestas");
            if (lista.isEmpty()) return decir("No hay propuestas guardadas en esta conciliación.");
            StringBuilder texto = new StringBuilder("Propuestas (" + lista.size() + "):");
            lista.forEach(p -> texto.append("\n- ").append(p.path("numero").asText()).append(" · ")
                    .append(p.path("tipo").asText()).append(" · ").append(p.path("estado").asText()));
            return decir(texto.toString());
        }
        if (datos.has("coincidencias")) {
            JsonNode lista = datos.path("coincidencias");
            if (lista.isEmpty()) return decir("No encontré pendientes con valores que coincidan.");
            JsonNode primera = lista.get(0);
            boolean puedeProponer = herramientas.stream().anyMatch(h -> "proponer_cruce".equals(h.nombre()));
            if (quiereProponer && puedeProponer) {
                List<Long> destinos = new ArrayList<>();
                primera.path("destinos").forEach(d -> destinos.add(d.path("id_partida").asLong()));
                return llamar("proponer_cruce", Map.of(
                        "id_conciliacion", datos.path("id_conciliacion").asLong(),
                        "id_origen", primera.path("origen").path("id_partida").asLong(),
                        "ids_destino", destinos,
                        "explicacion", "El valor coincide exactamente"));
            }
            StringBuilder texto = new StringBuilder("Coincidencias por valor (" + lista.size() + "):");
            lista.forEach(c -> {
                texto.append("\n• ").append(describir(c.path("origen"))).append("  ↔");
                c.path("destinos").forEach(d -> texto.append("  ").append(describir(d)));
            });
            return decir(texto.toString());
        }
        if (datos.has("partidas")) {
            StringBuilder texto = new StringBuilder("Hay " + datos.path("total").asInt() + " partidas pendientes.");
            datos.path("partidas").forEach(p -> texto.append("\n• ").append(describir(p)));
            return decir(texto.toString());
        }
        if (datos.has("partidas_por_estado")) {
            return decir("Conciliación " + datos.path("periodo").asText() + " de " + datos.path("banco").asText()
                    + " (" + datos.path("estado").asText() + "). Pendientes del banco: "
                    + datos.path("pendientes_banco").path("cantidad").asInt() + ". Pendientes contables: "
                    + datos.path("pendientes_contables").path("cantidad").asInt() + ".");
        }
        StringBuilder texto = new StringBuilder("Elija una conciliación para continuar.");
        datos.forEach(c -> texto.append("\n• ").append(c.path("periodo").asText()).append(" · ")
                .append(c.path("banco").asText()).append(" · ").append(c.path("estado").asText()));
        return decir(texto.toString());
    }

    /** Entiende "crea la conciliación de 2026-12" o "de diciembre 2026", y la cuenta por su número. */
    private RespuestaModelo crearConciliacion(JsonNode cuentas, String pedido,
                                              List<HerramientaAgente> herramientas) {
        if (herramientas.stream().noneMatch(h -> "proponer_nueva_conciliacion".equals(h.nombre()))) {
            return decir("Su rol no permite crear conciliaciones.");
        }
        List<JsonNode> posibles = new ArrayList<>();
        cuentas.forEach(c -> {
            if (pedido.contains(sinTildes(c.path("numero").asText()))) posibles.add(c);
        });
        if (posibles.isEmpty() && cuentas.size() == 1) posibles.add(cuentas.get(0));
        String periodo = periodo(pedido);
        if (posibles.size() == 1 && periodo != null) {
            return llamar("proponer_nueva_conciliacion", Map.of(
                    "id_cuenta", posibles.get(0).path("id_cuenta").asLong(), "periodo", periodo));
        }
        StringBuilder texto = new StringBuilder(
                "Escriba: crea la conciliación de AAAA-MM para la cuenta (número). Cuentas:");
        cuentas.forEach(c -> texto.append("\n- ").append(c.path("banco").asText()).append(" ")
                .append(c.path("numero").asText()));
        return decir(texto.toString());
    }

    private static String periodo(String pedido) {
        Matcher directo = Pattern.compile("(20\\d{2})-(0[1-9]|1[0-2])").matcher(pedido);
        if (directo.find()) return directo.group();
        for (int i = 0; i < MESES.size(); i++) {
            Matcher m = Pattern.compile(MESES.get(i) + "\\D{0,10}(20\\d{2})").matcher(pedido);
            if (m.find()) return String.format("%s-%02d", m.group(1), i + 1);
        }
        return null;
    }

    @Override
    public String proveedor() {
        return "simulado";
    }

    private String describir(JsonNode p) {
        return "#" + p.path("id_partida").asText() + " " + p.path("origen").asText().toLowerCase(Locale.ROOT)
                + " " + p.path("fecha").asText() + " " + p.path("descripcion").asText()
                + " $" + p.path("valor").asText();
    }

    private String ultimaPregunta(List<Map<String, Object>> mensajes) {
        for (int i = mensajes.size() - 1; i >= 0; i--) {
            if ("user".equals(mensajes.get(i).get("role")) && mensajes.get(i).get("content") instanceof String s) {
                return s;
            }
        }
        return "";
    }

    private static String sinTildes(String texto) {
        return Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
    }

    private JsonNode leer(String json) {
        try {
            return objectMapper.readTree(json);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Resultado de herramienta ilegible", e);
        }
    }

    private RespuestaModelo llamar(String nombre, Map<String, Object> argumentos) {
        String id = "sim_" + nombre;
        Map<String, Object> bloque = Map.of("type", "tool_use", "id", id, "name", nombre, "input", argumentos);
        return new RespuestaModelo("", List.of(new LlamadaHerramienta(id, nombre, argumentos)),
                List.of(bloque), "simulado", 0, 0);
    }

    private RespuestaModelo decir(String texto) {
        return new RespuestaModelo(MARCA + texto, List.of(),
                List.of(Map.of("type", "text", "text", MARCA + texto)), "simulado", 0, 0);
    }
}
