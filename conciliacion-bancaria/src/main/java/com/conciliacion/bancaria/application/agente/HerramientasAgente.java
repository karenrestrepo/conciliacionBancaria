package com.conciliacion.bancaria.application.agente;

import com.conciliacion.bancaria.domain.exception.RecursoNoEncontradoException;
import com.conciliacion.bancaria.domain.model.AdjuntoAgente;
import com.conciliacion.bancaria.domain.model.Cuenta;
import com.conciliacion.bancaria.domain.model.FiltrosReporte;
import com.conciliacion.bancaria.domain.port.in.ReportePendientesUseCase;
import com.conciliacion.bancaria.domain.port.out.CuentaRepositoryPort;
import com.conciliacion.bancaria.domain.model.Conciliacion;
import com.conciliacion.bancaria.domain.model.HerramientaAgente;
import com.conciliacion.bancaria.domain.model.PartidaConciliatoria;
import com.conciliacion.bancaria.domain.model.PropuestaAgente;
import com.conciliacion.bancaria.domain.port.out.ConciliacionRepositoryPort;
import com.conciliacion.bancaria.domain.port.out.PartidaRepositoryPort;
import com.conciliacion.bancaria.domain.port.out.PropuestaAgentePort;
import com.conciliacion.bancaria.shared.EstadoConciliacion;
import com.conciliacion.bancaria.shared.Rol;
import com.conciliacion.bancaria.shared.Permiso;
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
    private final CuentaRepositoryPort cuentaRepo;
    private final ReportePendientesUseCase reportes;

    public record Contexto(Long empresaId, Long idUsuario, Rol rol, java.util.Set<Permiso> permisos) {
        public Contexto(Long empresaId, Long idUsuario, Rol rol) {
            this(empresaId, idUsuario, rol, java.util.EnumSet.copyOf(Permiso.defaultsParaRol(rol)));
        }

        boolean puedeProponer() {
            return permisos.contains(Permiso.APROBAR_CONCILIACION);
        }

        boolean puedeCrear() {
            return permisos.contains(Permiso.CREAR_CONCILIACION);
        }
    }

    /** Datos para el modelo y, si hubo, la propuesta creada o reutilizada y el archivo ofrecido. */
    public record Resultado(Object datos, PropuestaAgente propuesta, AdjuntoAgente adjunto) {
        Resultado(Object datos, PropuestaAgente propuesta) {
            this(datos, propuesta, null);
        }
    }

    public List<HerramientaAgente> definiciones(Rol rol) {
        return definiciones(rol, Permiso.defaultsParaRol(rol));
    }

    /** Solo se ofrecen al modelo las herramientas que los permisos de la persona permiten. */
    public List<HerramientaAgente> definiciones(Rol rol, java.util.Set<Permiso> permisos) {
        List<HerramientaAgente> lista = new ArrayList<>();
        lista.add(new HerramientaAgente("listar_conciliaciones",
                "Lista las conciliaciones de la empresa con su período, banco, cuenta y estado.",
                esquema(Map.of(), List.of())));
        lista.add(new HerramientaAgente("resumen_conciliacion",
                "Estado y conteo de partidas de una conciliación, con totales de lo pendiente.",
                esquema(Map.of("id_conciliacion", entero()), List.of("id_conciliacion"))));
        lista.add(new HerramientaAgente("listar_pendientes",
                "Partidas pendientes de una conciliación. Se puede filtrar por origen o por texto de la descripción. "
                        + "Muestra hasta 60 por llamada; si hay_mas es verdadero, repite con 'desde' para seguir.",
                esquema(Map.of("id_conciliacion", entero(), "desde", entero(),
                                "origen", Map.of("type", "string", "enum", List.of("BANCARIO", "CONTABLE")),
                                "texto", cadena()),
                        List.of("id_conciliacion"))));
        lista.add(new HerramientaAgente("buscar_coincidencias",
                "Busca en el servidor partidas pendientes cuyo valor coincide exactamente: una con una, una con "
                        + "la suma de dos del otro lado, o una con la suma de varias (un grupo con la misma fecha o "
                        + "descripción, como una nómina). Un cruce puede tener cualquier cantidad de partidas.",
                esquema(Map.of("id_conciliacion", entero()), List.of("id_conciliacion"))));
        lista.add(new HerramientaAgente("listar_propuestas",
                "Propuestas guardadas de una conciliación y su estado actual: PENDIENTE, APLICADA, RECHAZADA "
                        + "u OBSOLETA.",
                esquema(Map.of("id_conciliacion", entero()), List.of("id_conciliacion"))));
        lista.add(new HerramientaAgente("listar_cuentas",
                "Cuentas bancarias activas de la empresa, para crear una conciliación.",
                esquema(Map.of(), List.of())));
        lista.add(new HerramientaAgente("generar_pdf_pendientes",
                "Entrega en el chat el PDF de pendientes de una conciliación. Sin filtros incluye todo el "
                        + "período; incluir_anteriores agrega pendientes de meses anteriores.",
                esquema(Map.of("id_conciliacion", entero(),
                                "origen", Map.of("type", "string", "enum", List.of("BANCARIO", "CONTABLE")),
                                "tipo_movimiento", Map.of("type", "string", "enum", List.of("DEBITO", "CREDITO")),
                                "incluir_anteriores", Map.of("type", "boolean")),
                        List.of("id_conciliacion"))));
        if (permisos.contains(Permiso.CREAR_CONCILIACION)) {
            lista.add(new HerramientaAgente("proponer_nueva_conciliacion",
                    "Propone crear la conciliación de una cuenta y un período YYYY-MM. Requiere confirmación.",
                    esquema(Map.of("id_cuenta", entero(), "periodo", cadena()),
                            List.of("id_cuenta", "periodo"))));
        }
        if (permisos.contains(Permiso.APROBAR_CONCILIACION)) {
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
            lista.add(new HerramientaAgente("proponer_gastos_bancarios",
                    "Propone marcar varias partidas del banco como gastos bancarios en una sola propuesta (usa esta "
                            + "cuando sean más de una; no hay límite de cantidad). Todas deben ser del banco y estar "
                            + "pendientes. Requiere una sola confirmación.",
                    esquema(Map.of("id_conciliacion", entero(),
                                    "ids_partidas", Map.of("type", "array", "items", entero()),
                                    "explicacion", cadena()),
                            List.of("id_conciliacion", "ids_partidas", "explicacion"))));
            lista.add(new HerramientaAgente("proponer_proximo_mes",
                    "Propone dejar una partida pendiente para un período posterior. Requiere confirmación.",
                    esquema(Map.of("id_conciliacion", entero(), "id_partida", entero(),
                                    "periodo_destino", cadena(), "explicacion", cadena()),
                            List.of("id_conciliacion", "id_partida", "periodo_destino", "explicacion"))));
        }
        Map<String, Permiso> requerido = Map.of(
                "listar_conciliaciones", Permiso.VER_CONCILIACIONES,
                "resumen_conciliacion", Permiso.VER_CONCILIACIONES,
                "listar_propuestas", Permiso.VER_CONCILIACIONES,
                "listar_cuentas", Permiso.VER_CONCILIACIONES,
                "listar_pendientes", Permiso.VER_MOVIMIENTOS,
                "buscar_coincidencias", Permiso.VER_MOVIMIENTOS,
                "generar_pdf_pendientes", Permiso.VER_MOVIMIENTOS);
        return lista.stream()
                .filter(h -> !requerido.containsKey(h.nombre()) || permisos.contains(requerido.get(h.nombre())))
                .toList();
    }

    @Transactional
    public Resultado ejecutar(Contexto contexto, String nombre, Map<String, Object> args) {
        return switch (nombre) {
            case "listar_conciliaciones" -> new Resultado(listarConciliaciones(contexto), null);
            case "resumen_conciliacion" -> new Resultado(resumen(conciliacion(contexto, args)), null);
            case "listar_pendientes" -> new Resultado(
                    pendientes(conciliacion(contexto, args), texto(args, "origen"), texto(args, "texto"), desde(args)), null);
            case "buscar_coincidencias" -> new Resultado(coincidencias(conciliacion(contexto, args)), null);
            case "listar_propuestas" -> new Resultado(
                    propuestas(conciliacion(contexto, args), contexto.idUsuario()), null);
            case "listar_cuentas" -> new Resultado(listarCuentas(contexto), null);
            case "generar_pdf_pendientes" -> reportePendientes(contexto, args);
            case "proponer_nueva_conciliacion" -> proponerNueva(contexto, numero(args, "id_cuenta"),
                    texto(args, "periodo"));
            case "proponer_cruce" -> proponer(contexto, args, PropuestaAgente.CRUZAR,
                    numero(args, "id_origen"), numeros(args, "ids_destino"), null);
            case "proponer_gasto_bancario" -> proponer(contexto, args, PropuestaAgente.GASTO_BANCARIO,
                    numero(args, "id_partida"), List.of(), null);
            case "proponer_gastos_bancarios" -> {
                List<Long> ids = numeros(args, "ids_partidas");
                if (ids.isEmpty()) throw new IllegalArgumentException("Falta indicar las partidas");
                yield proponer(contexto, args, PropuestaAgente.GASTO_BANCARIO,
                        ids.get(0), ids.subList(1, ids.size()), null);
            }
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

    private Object listarCuentas(Contexto contexto) {
        return Map.of("cuentas", cuentaRepo.listarActivasPorEmpresa(contexto.empresaId()).stream()
                .map(c -> mapa("id_cuenta", c.getId(), "banco", c.getNombreBanco(),
                        "numero", c.getNumeroCuenta(), "tipo", String.valueOf(c.getTipo())))
                .toList());
    }

    private Resultado reportePendientes(Contexto contexto, Map<String, Object> args) {
        Long id = conciliacion(contexto, args).getId();
        var filtros = new FiltrosReporte(opcion(args, "origen", "BANCARIO", "CONTABLE"),
                opcion(args, "tipo_movimiento", "DEBITO", "CREDITO"),
                "true".equalsIgnoreCase(texto(args, "incluir_anteriores")));
        String nombre = reportes.nombreArchivo(id, contexto.empresaId());
        return new Resultado(mapa("archivo", nombre, "aviso", "El PDF queda disponible en el chat."), null,
                new AdjuntoAgente(AdjuntoAgente.PDF_PENDIENTES, id, nombre, filtros));
    }

    private static String opcion(Map<String, Object> args, String nombre, String... validas) {
        String valor = texto(args, nombre);
        if (valor == null || valor.isBlank()) return null;
        if (!List.of(validas).contains(valor)) {
            throw new IllegalArgumentException("Valor no válido para '" + nombre + "'");
        }
        return valor;
    }

    private Resultado proponerNueva(Contexto contexto, Long idCuenta, String periodo) {
        if (!contexto.puedeCrear()) {
            throw new IllegalStateException("No tiene permiso para proponer este cambio");
        }
        Cuenta cuenta = exigirCuentaLibre(cuentaRepo, conciliacionRepo, contexto.empresaId(), idCuenta, periodo);
        String huella = "cuenta:" + idCuenta + "|" + periodo;
        // Las propuestas sin conciliación no se listan: se busca la repetida por su huella.
        PropuestaAgente propuesta = propuestaRepo
                .buscarCreacionPendiente(contexto.empresaId(), contexto.idUsuario(), huella)
                .orElseGet(() -> propuestaRepo.guardar(PropuestaAgente.builder()
                        .empresaId(contexto.empresaId())
                        .idCuenta(idCuenta)
                        .tipo(PropuestaAgente.CREAR_CONCILIACION)
                        .idsDestino(List.of())
                        .periodoDestino(periodo)
                        .explicacion("")
                        .resumen("Crear la conciliación de " + periodo + " para " + cuenta.getNombreBanco()
                                + ", cuenta " + cuenta.getNumeroCuenta())
                        .huella(huella)
                        .estado(PropuestaAgente.PENDIENTE)
                        .version(1)
                        .idUsuarioCreador(contexto.idUsuario())
                        .build()));
        return new Resultado(mapa("id_propuesta", propuesta.getId(), "estado", propuesta.getEstado(),
                "aviso", "Guardada. Todavía no se creó: la persona debe confirmarla."), propuesta);
    }

    /** Se comprueba al proponer y otra vez al confirmar. */
    static Cuenta exigirCuentaLibre(CuentaRepositoryPort cuentas, ConciliacionRepositoryPort conciliaciones,
                                    Long empresaId, Long idCuenta, String periodo) {
        if (periodo == null || !periodo.matches("\\d{4}-(0[1-9]|1[0-2])")) {
            throw new IllegalArgumentException("El período debe tener formato YYYY-MM");
        }
        Cuenta cuenta = cuentas.listarActivasPorEmpresa(empresaId).stream()
                .filter(c -> Objects.equals(c.getId(), idCuenta))
                .findFirst()
                .orElseThrow(() -> new RecursoNoEncontradoException("Cuenta no encontrada: " + idCuenta));
        if (conciliaciones.existePorPeriodoYCuenta(periodo, idCuenta)) {
            throw new IllegalStateException("Ya existe una conciliación de " + periodo + " para esa cuenta");
        }
        return cuenta;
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

    private Object propuestas(Conciliacion c, Long idUsuario) {
        return mapa("id_conciliacion", c.getId(), "propuestas", propuestaRepo.buscarPorConciliacion(c.getId())
                .stream().filter(p -> Objects.equals(p.getIdUsuarioCreador(), idUsuario))
                .limit(MAXIMO_FILAS)
                .map(p -> mapa("numero", p.getId(), "tipo", p.getTipo(), "estado", p.getEstado(),
                        "id_origen", p.getIdOrigen(), "ids_destino", p.getIdsDestino(),
                        "periodo_destino", p.getPeriodoDestino(), "detalle", p.getResumen()))
                .toList());
    }

    /** Posición desde la que se listan las partidas; permite recorrer más de MAXIMO_FILAS. */
    private static int desde(Map<String, Object> args) {
        return args.get("desde") == null ? 0 : (int) Math.max(0, aNumero(args.get("desde"), "desde"));
    }

    private Object pendientes(Conciliacion c, String origen, String texto, int desde) {
        String buscado = texto == null ? "" : texto.toLowerCase(Locale.ROOT);
        List<PartidaConciliatoria> lista = filtrarPendientes(partidaRepo.buscarPorConciliacion(c.getId())).stream()
                .filter(p -> origen == null || origen.isBlank() || origen.equals(p.getTipoOrigen()))
                .filter(p -> buscado.isBlank() || String.valueOf(p.getDescripcionMovimiento())
                        .toLowerCase(Locale.ROOT).contains(buscado))
                .toList();
        List<PartidaConciliatoria> pagina = lista.stream().skip(desde).limit(MAXIMO_FILAS).toList();
        return mapa("id_conciliacion", c.getId(), "total", lista.size(),
                "desde", desde, "mostradas", pagina.size(),
                "hay_mas", desde + pagina.size() < lista.size(),
                "partidas", pagina.stream().map(this::fila).toList());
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
        // Una contra muchas: grupos con la misma fecha o descripción cuya suma es exactamente el valor.
        if (lista.size() <= MAXIMO_PARA_PAREJAS) {
            for (PartidaConciliatoria a : lista) {
                if (encontradas.size() >= MAXIMO_COINCIDENCIAS) break;
                if (usadas.contains(a.getId())) continue;
                List<PartidaConciliatoria> otras = lista.stream()
                        .filter(p -> !p.getTipoOrigen().equals(a.getTipoOrigen()) && !usadas.contains(p.getId()))
                        .toList();
                buscarGrupo(a, otras).ifPresent(grupo -> {
                    encontradas.add(coincidencia(a, grupo));
                    usadas.add(a.getId());
                    grupo.forEach(p -> usadas.add(p.getId()));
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

    /** Grupos de 3 o más partidas del otro lado (misma fecha, misma descripción o ambas) que suman el valor. */
    private java.util.Optional<List<PartidaConciliatoria>> buscarGrupo(PartidaConciliatoria origen,
                                                                       List<PartidaConciliatoria> otras) {
        Map<String, List<PartidaConciliatoria>> grupos = new LinkedHashMap<>();
        for (PartidaConciliatoria p : otras) {
            String descripcion = String.valueOf(p.getDescripcionMovimiento())
                    .toLowerCase(Locale.ROOT).replaceAll("[^a-záéíóúñ ]", " ").replaceAll("\\s+", " ").trim();
            grupos.computeIfAbsent("f:" + p.getFechaMovimiento(), k -> new ArrayList<>()).add(p);
            grupos.computeIfAbsent("d:" + descripcion, k -> new ArrayList<>()).add(p);
            grupos.computeIfAbsent("fd:" + p.getFechaMovimiento() + "|" + descripcion, k -> new ArrayList<>()).add(p);
        }
        for (List<PartidaConciliatoria> grupo : grupos.values()) {
            if (grupo.size() < 3) continue;
            BigDecimal suma = grupo.stream().map(PartidaConciliatoria::getMontoMovimiento)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            if (suma.compareTo(origen.getMontoMovimiento()) == 0) return java.util.Optional.of(grupo);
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
            throw new IllegalStateException("No tiene permiso para proponer este cambio");
        }
        Conciliacion c = conciliacion(contexto, args);
        exigirEnRevision(c);
        ValidadorPropuesta.Validada validada = ValidadorPropuesta.validar(tipo, idOrigen, idsDestino,
                periodoDestino, c.getPeriodo(), partidaRepo.buscarPorConciliacion(c.getId()));

        // Pedir dos veces lo mismo reutiliza la propuesta pendiente.
        PropuestaAgente propuesta = propuestaRepo.buscarPorConciliacion(c.getId()).stream()
                .filter(p -> PropuestaAgente.PENDIENTE.equals(p.getEstado())
                        && Objects.equals(contexto.idUsuario(), p.getIdUsuarioCreador())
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
                "aviso", "Guardada. Todavía no se aplicó: la persona debe confirmarla."), propuesta);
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
