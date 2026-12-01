package com.conciliacion.bancaria.application.agente;

import com.conciliacion.bancaria.domain.exception.RecursoNoEncontradoException;
import com.conciliacion.bancaria.domain.model.Conciliacion;
import com.conciliacion.bancaria.domain.model.HerramientaAgente;
import com.conciliacion.bancaria.domain.model.PartidaConciliatoria;
import com.conciliacion.bancaria.domain.model.PropuestaAgente;
import com.conciliacion.bancaria.domain.port.out.ConciliacionRepositoryPort;
import com.conciliacion.bancaria.domain.port.out.PartidaRepositoryPort;
import com.conciliacion.bancaria.domain.port.out.PropuestaAgentePort;
import com.conciliacion.bancaria.shared.EstadoConciliacion;
import com.conciliacion.bancaria.shared.Rol;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * Las únicas acciones que el agente puede pedir. Aquí se comprueban la empresa, el rol y los
 * datos: nada depende de lo que diga el modelo. Ninguna modifica la conciliación.
 */
@Component
@RequiredArgsConstructor
public class HerramientasAgente {

    static final int MAXIMO_FILAS = 60;
    private static final int MAXIMO_COINCIDENCIAS = 20;
    /** Evita combinaciones sin fin en conciliaciones muy grandes. */
    private static final int MAXIMO_PARA_PAREJAS = 300;

    private final ConciliacionRepositoryPort conciliacionRepo;
    private final PartidaRepositoryPort partidaRepo;
    private final PropuestaAgentePort propuestaRepo;

    public record Contexto(Long empresaId, Long idUsuario, Rol rol) {
        boolean puedeProponer() {
            return rol == Rol.CONTADOR || rol == Rol.ADMIN;
        }
    }

    /** Datos para el modelo y, si se creó o reutilizó una propuesta, cuál. */
    public record Resultado(Object datos, PropuestaAgente propuesta) {
    }

    public List<HerramientaAgente> definiciones(Rol rol) {
        List<HerramientaAgente> lista = new ArrayList<>();
        lista.add(new HerramientaAgente("listar_conciliaciones",
                "Lista las conciliaciones de la empresa con su período, banco, cuenta y estado.",
                esquema(Map.of(), List.of())));
        lista.add(new HerramientaAgente("resumen_conciliacion",
                "Estado y conteo de partidas de una conciliación, con totales de lo pendiente.",
                esquema(Map.of("id_conciliacion", entero()), List.of("id_conciliacion"))));
        lista.add(new HerramientaAgente("listar_pendientes",
                "Partidas pendientes de una conciliación. Se puede filtrar por origen o por texto de la descripción.",
                esquema(Map.of("id_conciliacion", entero(),
                                "origen", Map.of("type", "string", "enum", List.of("BANCARIO", "CONTABLE")),
                                "texto", cadena()),
                        List.of("id_conciliacion"))));
        lista.add(new HerramientaAgente("buscar_coincidencias",
                "Busca en el servidor partidas pendientes cuyo valor coincide exactamente: una del banco con una "
                        + "contable, o una con la suma de dos del otro lado.",
                esquema(Map.of("id_conciliacion", entero()), List.of("id_conciliacion"))));
        lista.add(new HerramientaAgente("listar_propuestas",
                "Propuestas guardadas de una conciliación y su estado actual: PENDIENTE, APLICADA, RECHAZADA "
                        + "u OBSOLETA.",
                esquema(Map.of("id_conciliacion", entero()), List.of("id_conciliacion"))));
        if (new Contexto(null, null, rol).puedeProponer()) {
            lista.add(new HerramientaAgente("proponer_cruce",
                    "Guarda una propuesta de cruce para que la persona la confirme. No cruza nada por sí sola.",
                    esquema(Map.of("id_conciliacion", entero(), "id_origen", entero(),
                                    "ids_destino", Map.of("type", "array", "items", entero()),
                                    "explicacion", cadena()),
                            List.of("id_conciliacion", "id_origen", "ids_destino", "explicacion"))));
            lista.add(new HerramientaAgente("proponer_gasto_bancario",
                    "Propone marcar una partida del banco como gasto bancario: se suma al total GASTOS BANCARIOS "
                            + "AGRUPADOS, que queda pendiente hasta cruzarlo con el auxiliar. No sirve para ese total. "
                            + "Requiere confirmación.",
                    esquema(Map.of("id_conciliacion", entero(), "id_partida", entero(), "explicacion", cadena()),
                            List.of("id_conciliacion", "id_partida", "explicacion"))));
            lista.add(new HerramientaAgente("proponer_proximo_mes",
                    "Propone dejar una partida pendiente para un período posterior. Requiere confirmación.",
                    esquema(Map.of("id_conciliacion", entero(), "id_partida", entero(),
                                    "periodo_destino", cadena(), "explicacion", cadena()),
                            List.of("id_conciliacion", "id_partida", "periodo_destino", "explicacion"))));
        }
        return lista;
    }

    @Transactional
    public Resultado ejecutar(Contexto contexto, String nombre, Map<String, Object> args) {
        return switch (nombre) {
            case "listar_conciliaciones" -> new Resultado(listarConciliaciones(contexto), null);
            case "resumen_conciliacion" -> new Resultado(resumen(conciliacion(contexto, args)), null);
            case "listar_pendientes" -> new Resultado(
                    pendientes(conciliacion(contexto, args), texto(args, "origen"), texto(args, "texto")), null);
            case "buscar_coincidencias" -> new Resultado(coincidencias(conciliacion(contexto, args)), null);
            case "listar_propuestas" -> new Resultado(propuestas(conciliacion(contexto, args)), null);
            case "proponer_cruce" -> proponer(contexto, args, PropuestaAgente.CRUZAR,
                    numero(args, "id_origen"), numeros(args, "ids_destino"), null);
            case "proponer_gasto_bancario" -> proponer(contexto, args, PropuestaAgente.GASTO_BANCARIO,
                    numero(args, "id_partida"), List.of(), null);
            case "proponer_proximo_mes" -> proponer(contexto, args, PropuestaAgente.PROXIMO_MES,
                    numero(args, "id_partida"), List.of(), texto(args, "periodo_destino"));
            default -> throw new IllegalArgumentException("Herramienta desconocida: " + nombre);
        };
    }

    // ── Consultas ────────────────────────────────────────────────────────────

    private Object listarConciliaciones(Contexto contexto) {
        return conciliacionRepo.buscarPorEmpresa(contexto.empresaId()).stream()
                .map(c -> mapa("id_conciliacion", c.getId(), "periodo", c.getPeriodo(),
                        "banco", c.getNombreBanco(), "cuenta", c.getNumeroCuenta(),
                        "estado", c.getEstado().name()))
                .toList();
    }

    private Object resumen(Conciliacion c) {
        List<PartidaConciliatoria> partidas = partidaRepo.buscarPorConciliacion(c.getId());
        Map<String, Object> porEstado = new LinkedHashMap<>();
        partidas.forEach(p -> porEstado.merge(nombreEstado(p.getEstado()), 1,
                (a, b) -> (Integer) a + (Integer) b));
        return mapa("id_conciliacion", c.getId(), "periodo", c.getPeriodo(), "banco", c.getNombreBanco(),
                "estado", c.getEstado().name(), "partidas_por_estado", porEstado,
                "pendientes_banco", totales(partidas, "BANCARIO"),
                "pendientes_contables", totales(partidas, "CONTABLE"),
                "recibidas_de_periodos_anteriores", partidaRepo
                        .buscarPendientesDeOtrasConciliaciones(c.getIdCuenta(), c.getId()).size());
    }

    /** Nombres que no se confundan: ARRASTRADA sale de esta conciliación hacia un período posterior. */
    private static String nombreEstado(String estado) {
        return "ARRASTRADA".equals(estado) ? "DEJADA_PARA_UN_PERIODO_POSTERIOR" : String.valueOf(estado);
    }

    private Map<String, Object> totales(List<PartidaConciliatoria> partidas, String origen) {
        List<PartidaConciliatoria> lista = filtrarPendientes(partidas).stream()
                .filter(p -> origen.equals(p.getTipoOrigen())).toList();
        return mapa("cantidad", lista.size(),
                "total_debitos", sumar(lista, "DEBITO"), "total_creditos", sumar(lista, "CREDITO"));
    }

    private String sumar(List<PartidaConciliatoria> lista, String tipo) {
        return lista.stream()
                .filter(p -> tipo.equals(p.getTipoMovimiento()) && p.getMontoMovimiento() != null)
                .map(PartidaConciliatoria::getMontoMovimiento)
                .reduce(BigDecimal.ZERO, BigDecimal::add).toPlainString();
    }

    private Object propuestas(Conciliacion c) {
        return mapa("id_conciliacion", c.getId(), "propuestas", propuestaRepo.buscarPorConciliacion(c.getId())
                .stream().limit(MAXIMO_FILAS)
                .map(p -> mapa("numero", p.getId(), "tipo", p.getTipo(), "estado", p.getEstado(),
                        "id_origen", p.getIdOrigen(), "ids_destino", p.getIdsDestino(),
                        "periodo_destino", p.getPeriodoDestino(), "detalle", p.getResumen()))
                .toList());
    }

    private Object pendientes(Conciliacion c, String origen, String texto) {
        String buscado = texto == null ? "" : texto.toLowerCase(Locale.ROOT);
        List<PartidaConciliatoria> lista = filtrarPendientes(partidaRepo.buscarPorConciliacion(c.getId())).stream()
                .filter(p -> origen == null || origen.isBlank() || origen.equals(p.getTipoOrigen()))
                .filter(p -> buscado.isBlank() || String.valueOf(p.getDescripcionMovimiento())
                        .toLowerCase(Locale.ROOT).contains(buscado))
                .toList();
        return mapa("id_conciliacion", c.getId(), "total", lista.size(),
                "mostradas", Math.min(lista.size(), MAXIMO_FILAS),
                "partidas", lista.stream().limit(MAXIMO_FILAS).map(this::fila).toList());
    }

    private Object coincidencias(Conciliacion c) {
        List<PartidaConciliatoria> lista = filtrarPendientes(partidaRepo.buscarPorConciliacion(c.getId())).stream()
                .filter(p -> p.getMontoMovimiento() != null && p.getMontoMovimiento().signum() > 0)
                .toList();
        List<Object> encontradas = new ArrayList<>();
        List<Long> usadas = new ArrayList<>();

        // Primero uno a uno; después un movimiento que cubre dos.
        for (PartidaConciliatoria a : lista) {
            if (!"BANCARIO".equals(a.getTipoOrigen())) continue;
            for (PartidaConciliatoria b : lista) {
                if (encontradas.size() >= MAXIMO_COINCIDENCIAS || usadas.contains(a.getId())) break;
                if ("CONTABLE".equals(b.getTipoOrigen()) && !usadas.contains(b.getId())
                        && a.getMontoMovimiento().compareTo(b.getMontoMovimiento()) == 0) {
                    encontradas.add(coincidencia(a, List.of(b)));
                    usadas.add(a.getId());
                    usadas.add(b.getId());
                }
            }
        }
        if (lista.size() <= MAXIMO_PARA_PAREJAS) {
            for (PartidaConciliatoria a : lista) {
                if (encontradas.size() >= MAXIMO_COINCIDENCIAS) break;
                if (usadas.contains(a.getId())) continue;
                List<PartidaConciliatoria> otras = lista.stream()
                        .filter(p -> !p.getTipoOrigen().equals(a.getTipoOrigen()) && !usadas.contains(p.getId()))
                        .toList();
                buscarPareja(a, otras).ifPresent(pareja -> {
                    encontradas.add(coincidencia(a, pareja));
                    usadas.add(a.getId());
                    pareja.forEach(p -> usadas.add(p.getId()));
                });
            }
        }
        return mapa("id_conciliacion", c.getId(), "total", encontradas.size(), "coincidencias", encontradas,
                "criterio", "valor exacto; revisar fecha y descripción antes de proponer");
    }

    private java.util.Optional<List<PartidaConciliatoria>> buscarPareja(PartidaConciliatoria origen,
                                                                        List<PartidaConciliatoria> otras) {
        for (int i = 0; i < otras.size(); i++) {
            for (int j = i + 1; j < otras.size(); j++) {
                if (otras.get(i).getMontoMovimiento().add(otras.get(j).getMontoMovimiento())
                        .compareTo(origen.getMontoMovimiento()) == 0) {
                    return java.util.Optional.of(List.of(otras.get(i), otras.get(j)));
                }
            }
        }
        return java.util.Optional.empty();
    }

    private Map<String, Object> coincidencia(PartidaConciliatoria origen, List<PartidaConciliatoria> destinos) {
        return mapa("origen", fila(origen), "destinos", destinos.stream().map(this::fila).toList());
    }

    // ── Propuestas ───────────────────────────────────────────────────────────

    private Resultado proponer(Contexto contexto, Map<String, Object> args, String tipo,
                               Long idOrigen, List<Long> idsDestino, String periodoDestino) {
        if (!contexto.puedeProponer()) {
            throw new IllegalStateException("El rol del usuario no permite proponer cambios");
        }
        Conciliacion c = conciliacion(contexto, args);
        exigirEnRevision(c);
        ValidadorPropuesta.Validada validada = ValidadorPropuesta.validar(tipo, idOrigen, idsDestino,
                periodoDestino, c.getPeriodo(), partidaRepo.buscarPorConciliacion(c.getId()));

        // Pedir dos veces lo mismo reutiliza la propuesta pendiente.
        PropuestaAgente propuesta = propuestaRepo.buscarPorConciliacion(c.getId()).stream()
                .filter(p -> PropuestaAgente.PENDIENTE.equals(p.getEstado())
                        && tipo.equals(p.getTipo())
                        && validada.huella().equals(p.getHuella())
                        && Objects.equals(idOrigen, p.getIdOrigen())
                        && Objects.equals(periodoDestino, p.getPeriodoDestino()))
                .findFirst()
                .orElseGet(() -> propuestaRepo.guardar(PropuestaAgente.builder()
                        .empresaId(contexto.empresaId())
                        .idConciliacion(c.getId())
                        .tipo(tipo)
                        .idOrigen(idOrigen)
                        .idsDestino(idsDestino)
                        .periodoDestino(periodoDestino)
                        .explicacion(recortar(texto(args, "explicacion"), 500))
                        .resumen(validada.resumen())
                        .diferencia(validada.diferencia())
                        .huella(validada.huella())
                        .estado(PropuestaAgente.PENDIENTE)
                        .version(1)
                        .idUsuarioCreador(contexto.idUsuario())
                        .build()));

        return new Resultado(mapa("id_propuesta", propuesta.getId(), "estado", propuesta.getEstado(),
                "diferencia", validada.diferencia() == null ? null : validada.diferencia().toPlainString(),
                "aviso", "Guardada. Todavía no se aplicó: la persona debe confirmarla en pantalla."), propuesta);
    }

    static void exigirEnRevision(Conciliacion c) {
        if (c.getEstado() != EstadoConciliacion.EN_REVISION) {
            throw new IllegalStateException(
                    "Solo se pueden proponer cambios en una conciliación en revisión; esta está " + c.getEstado());
        }
    }

    // ── Apoyo ────────────────────────────────────────────────────────────────

    private Conciliacion conciliacion(Contexto contexto, Map<String, Object> args) {
        Long id = numero(args, "id_conciliacion");
        return conciliacionRepo.buscarPorId(id)
                // La de otra empresa se trata como inexistente
                .filter(c -> Objects.equals(c.getEmpresaId(), contexto.empresaId()))
                .orElseThrow(() -> new RecursoNoEncontradoException("Conciliación no encontrada: " + id));
    }

    private List<PartidaConciliatoria> filtrarPendientes(List<PartidaConciliatoria> partidas) {
        return partidas.stream().filter(p -> "PENDIENTE".equals(p.getEstado())).toList();
    }

    private Map<String, Object> fila(PartidaConciliatoria p) {
        return mapa("id_partida", p.getId(), "origen", p.getTipoOrigen(),
                "fecha", p.getFechaMovimiento() == null ? null : p.getFechaMovimiento().toString(),
                "descripcion", p.getDescripcionMovimiento(), "tipo", p.getTipoMovimiento(),
                "valor", p.getMontoMovimiento() == null ? null : p.getMontoMovimiento().toPlainString());
    }

    private static Map<String, Object> mapa(Object... paresClaveValor) {
        Map<String, Object> mapa = new LinkedHashMap<>();
        for (int i = 0; i < paresClaveValor.length; i += 2) {
            mapa.put((String) paresClaveValor[i], paresClaveValor[i + 1]);
        }
        return mapa;
    }

    private static Long numero(Map<String, Object> args, String nombre) {
        return aNumero(args.get(nombre), nombre);
    }

    private static Long aNumero(Object valor, String nombre) {
        if (valor instanceof Integer || valor instanceof Long) {
            return ((Number) valor).longValue();
        }
        if (valor instanceof String s && s.matches("\\d{1,18}")) {
            return Long.parseLong(s);
        }
        throw new IllegalArgumentException("Falta el dato '" + nombre + "' o no es un número");
    }

    private static List<Long> numeros(Map<String, Object> args, String nombre) {
        if (args.get(nombre) instanceof List<?> lista) {
            return lista.stream().map(v -> aNumero(v, nombre)).toList();
        }
        throw new IllegalArgumentException("Falta la lista '" + nombre + "'");
    }

    private static String texto(Map<String, Object> args, String nombre) {
        Object valor = args.get(nombre);
        return valor == null ? null : valor.toString().trim();
    }

    private static String recortar(String texto, int maximo) {
        if (texto == null) return "";
        return texto.length() <= maximo ? texto : texto.substring(0, maximo);
    }

    private static Map<String, Object> esquema(Map<String, Object> propiedades, List<String> obligatorias) {
        return Map.of("type", "object", "properties", propiedades, "required", obligatorias);
    }

    private static Map<String, Object> entero() {
        return Map.of("type", "integer");
    }

    private static Map<String, Object> cadena() {
        return Map.of("type", "string");
    }
}
