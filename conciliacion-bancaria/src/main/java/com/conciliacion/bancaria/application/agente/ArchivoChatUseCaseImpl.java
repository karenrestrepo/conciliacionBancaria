package com.conciliacion.bancaria.application.agente;

import com.conciliacion.bancaria.domain.exception.CsvValidationException;
import com.conciliacion.bancaria.domain.exception.RecursoNoEncontradoException;
import com.conciliacion.bancaria.domain.model.Conciliacion;
import com.conciliacion.bancaria.domain.model.LecturaExtracto;
import com.conciliacion.bancaria.domain.model.PartidaConciliatoria;
import com.conciliacion.bancaria.domain.model.ResultadoAuxiliar;
import com.conciliacion.bancaria.domain.model.ResultadoLectura;
import com.conciliacion.bancaria.domain.model.ResumenCargaAuxiliar;
import com.conciliacion.bancaria.domain.port.in.ArchivoChatUseCase;
import com.conciliacion.bancaria.domain.port.in.JobStatusUseCase;
import com.conciliacion.bancaria.domain.port.in.LecturaAuxiliarIaUseCase;
import com.conciliacion.bancaria.domain.port.in.LecturaIaUseCase;
import com.conciliacion.bancaria.domain.port.out.ConciliacionRepositoryPort;
import com.conciliacion.bancaria.domain.port.out.MovimientoRepositoryPort;
import com.conciliacion.bancaria.domain.port.out.PartidaRepositoryPort;
import com.conciliacion.bancaria.domain.port.out.SugerenciaRepositoryPort;
import com.conciliacion.bancaria.shared.Rol;
import com.conciliacion.bancaria.shared.Permiso;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Las lecturas por confirmar viven en memoria: si la aplicación se reinicia, se sube de nuevo. */
@Slf4j
@Service
public class ArchivoChatUseCaseImpl implements ArchivoChatUseCase {

    static final int MAXIMO_BYTES = 10 * 1024 * 1024;
    private static final Duration VIGENCIA = Duration.ofMinutes(30);
    private static final int MAXIMO_PENDIENTES = 20;
    private static final int MUESTRA = 5;

    private final LecturaIaUseCase lecturaExtracto;
    private final LecturaAuxiliarIaUseCase lecturaAuxiliar;
    private final JobStatusUseCase jobs;
    private final ConciliacionRepositoryPort conciliacionRepo;
    private final MovimientoRepositoryPort movimientoRepo;
    private final PartidaRepositoryPort partidaRepo;
    private final SugerenciaRepositoryPort sugerenciaRepo;
    private final Map<String, Pendiente> pendientes = new ConcurrentHashMap<>();

    /** Cuánto se espera al motor antes de responder que sigue trabajando. */
    long esperaMaximaMs = 90_000;

    private record Pendiente(Persona persona, Long idConciliacion, Tipo tipo, byte[] contenido,
                             LecturaExtracto extracto, ResultadoAuxiliar auxiliar, Instant vence) {}

    public ArchivoChatUseCaseImpl(LecturaIaUseCase lecturaExtracto, LecturaAuxiliarIaUseCase lecturaAuxiliar,
                                  JobStatusUseCase jobs, ConciliacionRepositoryPort conciliacionRepo,
                                  MovimientoRepositoryPort movimientoRepo, PartidaRepositoryPort partidaRepo,
                                  SugerenciaRepositoryPort sugerenciaRepo) {
        this.lecturaExtracto = lecturaExtracto;
        this.lecturaAuxiliar = lecturaAuxiliar;
        this.jobs = jobs;
        this.conciliacionRepo = conciliacionRepo;
        this.movimientoRepo = movimientoRepo;
        this.partidaRepo = partidaRepo;
        this.sugerenciaRepo = sugerenciaRepo;
    }

    @Override
    public Resultado cargar(Persona persona, Long idConciliacion, Tipo tipo, byte[] contenido) {
        exigirPermiso(persona);
        exigirDeLaEmpresa(persona, idConciliacion);
        if (contenido == null || contenido.length == 0) return rechazo("El archivo está vacío.");
        if (contenido.length > MAXIMO_BYTES) return rechazo("El archivo supera los 10 MB.");
        try {
            return tipo == Tipo.EXTRACTO
                    ? extracto(persona, idConciliacion, contenido)
                    : auxiliar(persona, idConciliacion, contenido);
        } catch (CsvValidationException | IllegalStateException | IllegalArgumentException e) {
            return rechazo(e.getMessage());
        }
    }

    @Override
    public Resultado confirmar(Persona persona, String token) {
        exigirPermiso(persona);
        // Se retira antes de cargar: un segundo clic ya no la encuentra.
        Pendiente p = retirar(persona, token);
        exigirDeLaEmpresa(persona, p.idConciliacion());
        try {
            if (p.tipo() == Tipo.EXTRACTO) {
                String jobId = lecturaExtracto.confirmar(p.idConciliacion(), p.extracto(), true);
                return cargado(p.idConciliacion(), "Extracto cargado con su confirmación.", jobId);
            }
            ResumenCargaAuxiliar resumen = lecturaAuxiliar.confirmar(p.idConciliacion(), p.contenido(),
                    p.auxiliar().getRevision().getMapeo(), p.auxiliar().getLectura());
            return cargado(p.idConciliacion(), "Auxiliar cargado con su confirmación. " + cambios(resumen),
                    resumen.getJobId());
        } catch (CsvValidationException | IllegalStateException | IllegalArgumentException e) {
            return rechazo(e.getMessage());
        }
    }

    @Override
    public void descartar(Persona persona, String token) {
        retirar(persona, token);
    }

    private Resultado extracto(Persona persona, Long idConciliacion, byte[] contenido) {
        ResultadoLectura r = lecturaExtracto.procesar(idConciliacion, contenido);
        var revision = r.getRevision();
        return switch (r.getEstado()) {
            case CARGADO -> cargado(idConciliacion, r.getMensaje() + "."
                    + lista("Avisos", revision.getAdvertencias()), r.getJobId());
            case RECHAZADO -> rechazo(r.getMensaje() + lista("Errores", revision.getErrores()));
            case REQUIERE_CONFIRMACION -> porConfirmar(
                    new Pendiente(persona, idConciliacion, Tipo.EXTRACTO, null, revision.getLectura(), null,
                            Instant.now().plus(VIGENCIA)),
                    r.getMensaje(), revision.getLectura().getMovimientos(), revision.getAdvertencias());
        };
    }

    private Resultado auxiliar(Persona persona, Long idConciliacion, byte[] contenido) {
        ResultadoAuxiliar r = lecturaAuxiliar.procesar(idConciliacion, contenido);
        var revision = r.getRevision();
        return switch (r.getEstado()) {
            case CARGADO -> cargado(idConciliacion, r.getMensaje() + ". " + cambios(r.getResumen())
                    + lista("Avisos", revision.getAdvertencias()), r.getResumen().getJobId());
            case RECHAZADO -> rechazo(r.getMensaje() + lista("Errores", revision.getErrores()));
            case REQUIERE_CONFIRMACION -> porConfirmar(
                    new Pendiente(persona, idConciliacion, Tipo.AUXILIAR, contenido, null, r,
                            Instant.now().plus(VIGENCIA)),
                    r.getMensaje(), revision.getMovimientos(), revision.getAdvertencias());
        };
    }

    private Resultado porConfirmar(Pendiente pendiente, String motivo,
                                   List<LecturaExtracto.MovimientoLeido> movimientos,
                                   List<String> advertencias) {
        pendientes.values().removeIf(p -> p.vence().isBefore(Instant.now())
                || (p.persona().idUsuario().equals(pendiente.persona().idUsuario())
                    && p.idConciliacion().equals(pendiente.idConciliacion()) && p.tipo() == pendiente.tipo()));
        if (pendientes.size() >= MAXIMO_PENDIENTES) pendientes.clear();
        String token = UUID.randomUUID().toString();
        pendientes.put(token, pendiente);

        StringBuilder texto = new StringBuilder(motivo).append(". No se ha cargado nada.");
        texto.append(lista("Avisos", advertencias));
        texto.append("\nSe leyeron ").append(movimientos.size()).append(" movimientos. Primeros:");
        movimientos.stream().limit(MUESTRA).forEach(m -> texto.append("\n- ").append(m.getFecha())
                .append(" ").append(m.getDescripcion()).append(" ").append(m.getTipo())
                .append(" $").append(m.getMonto().toPlainString()));
        texto.append("\nRevise y confirme solo si corresponden a su archivo.");
        return new Resultado(Estado.REQUIERE_CONFIRMACION, texto.toString(), token);
    }

    private Resultado cargado(Long idConciliacion, String inicio, String jobId) {
        return new Resultado(Estado.CARGADO, inicio + "\n" + esperarMotor(idConciliacion, jobId), null);
    }

    /** Responde cuando el motor termina, para que lo que se pregunte después ya esté al día. */
    private String esperarMotor(Long idConciliacion, String jobId) {
        if (jobId != null) {
            long limite = System.currentTimeMillis() + esperaMaximaMs;
            while (true) {
                var estado = jobs.obtenerEstado(jobId);
                if ("COMPLETED".equals(estado.estado())) break;
                if ("FAILED".equals(estado.estado())) {
                    return "El archivo se guardó, pero el motor de conciliación falló. Reprocese desde la pantalla.";
                }
                if (System.currentTimeMillis() >= limite) {
                    return "El motor sigue trabajando. Pregunte por el estado en un momento.";
                }
                try {
                    Thread.sleep(500);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return "El motor sigue trabajando. Pregunte por el estado en un momento.";
                }
            }
        }
        boolean hayBanco = !movimientoRepo.buscarTodosBancariosPorConciliacion(idConciliacion).isEmpty();
        boolean hayAuxiliar = !movimientoRepo.buscarTodosContablesPorConciliacion(idConciliacion).isEmpty();
        if (!hayBanco) return "Falta cargar el extracto.";
        if (!hayAuxiliar) return "Falta cargar el auxiliar.";
        List<PartidaConciliatoria> abiertas = partidaRepo.buscarPorConciliacion(idConciliacion).stream()
                .filter(p -> "PENDIENTE".equals(p.getEstado())).toList();
        long banco = abiertas.stream().filter(p -> "BANCARIO".equals(p.getTipoOrigen())).count();
        long sugerencias = sugerenciaRepo.buscarBancarioIdsConSugerenciaPendiente(idConciliacion).size();
        return "Conciliación procesada. Pendientes del banco: " + banco + ". Pendientes contables: "
                + (abiertas.size() - banco) + ". Sugerencias de cruce por revisar en la pantalla: "
                + sugerencias + ".";
    }

    private String cambios(ResumenCargaAuxiliar r) {
        return "Nuevos: " + r.getNuevos() + ", anulados: " + r.getAnulados() + ".";
    }

    private String lista(String titulo, List<String> elementos) {
        if (elementos == null || elementos.isEmpty()) return "";
        List<String> visibles = new ArrayList<>(elementos.subList(0, Math.min(MUESTRA, elementos.size())));
        return "\n" + titulo + ":\n- " + String.join("\n- ", visibles);
    }

    private Resultado rechazo(String texto) {
        return new Resultado(Estado.RECHAZADO, texto, null);
    }

    private Pendiente retirar(Persona persona, String token) {
        Pendiente p = pendientes.get(token);
        if (p == null || !p.persona().idUsuario().equals(persona.idUsuario())
                || p.vence().isBefore(Instant.now()) || !pendientes.remove(token, p)) {
            throw new IllegalStateException("Esa lectura ya no está pendiente. Suba el archivo de nuevo.");
        }
        return p;
    }

    private void exigirPermiso(Persona persona) {
        if (!persona.permisos().contains(Permiso.CARGAR_ARCHIVOS)) {
            throw new IllegalStateException("No tiene permiso para cargar archivos");
        }
    }

    private void exigirDeLaEmpresa(Persona persona, Long idConciliacion) {
        conciliacionRepo.buscarPorId(idConciliacion)
                .filter(c -> Objects.equals(c.getEmpresaId(), persona.empresaId()))
                .map(Conciliacion::getId)
                .orElseThrow(() -> new RecursoNoEncontradoException(
                        "Conciliación no encontrada: " + idConciliacion));
    }
}
