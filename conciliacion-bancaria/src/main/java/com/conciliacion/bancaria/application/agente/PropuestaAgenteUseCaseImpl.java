package com.conciliacion.bancaria.application.agente;

import com.conciliacion.bancaria.shared.Permiso;
import java.util.Set;

import com.conciliacion.bancaria.domain.port.in.ConciliacionUseCase;
import com.conciliacion.bancaria.domain.port.out.CuentaRepositoryPort;
import com.conciliacion.bancaria.domain.exception.RecursoNoEncontradoException;
import com.conciliacion.bancaria.domain.model.Conciliacion;
import com.conciliacion.bancaria.domain.model.PropuestaAgente;
import com.conciliacion.bancaria.domain.port.in.CierreUseCase;
import com.conciliacion.bancaria.domain.port.in.PropuestaAgenteUseCase;
import com.conciliacion.bancaria.domain.port.out.ConciliacionRepositoryPort;
import com.conciliacion.bancaria.domain.port.out.PartidaRepositoryPort;
import com.conciliacion.bancaria.domain.port.out.PropuestaAgentePort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;

/** Decisión de la persona sobre una propuesta. El modelo no puede llegar a este código. */
@Service
@RequiredArgsConstructor
public class PropuestaAgenteUseCaseImpl implements PropuestaAgenteUseCase {

    private final PropuestaAgentePort propuestaRepo;
    private final ConciliacionRepositoryPort conciliacionRepo;
    private final PartidaRepositoryPort partidaRepo;
    private final CierreUseCase cierreUseCase;
    private final CuentaRepositoryPort cuentaRepo;
    private final ConciliacionUseCase conciliacionUseCase;

    @Override
    @Transactional(readOnly = true)
    public List<PropuestaAgente> listar(Long idConciliacion, Long empresaId, Long idUsuario) {
        conciliacion(idConciliacion, empresaId);
        return propuestaRepo.buscarPorConciliacion(idConciliacion).stream()
                .filter(p -> Objects.equals(p.getIdUsuarioCreador(), idUsuario))
                .toList();
    }

    @Override
    @Transactional
    public PropuestaAgente confirmar(Long idPropuesta, int version, Long empresaId, Long idUsuario,
                                     Set<Permiso> permisos) {
        PropuestaAgente propuesta = pendiente(idPropuesta, version, empresaId, idUsuario);
        exigirPermiso(propuesta, permisos);
        if (PropuestaAgente.CREAR_CONCILIACION.equals(propuesta.getTipo())) {
            return crear(propuesta, empresaId, idUsuario);
        }
        Conciliacion conciliacion = conciliacion(propuesta.getIdConciliacion(), empresaId);

        boolean vigente;
        try {
            HerramientasAgente.exigirEnRevision(conciliacion);
            vigente = ValidadorPropuesta.validar(propuesta.getTipo(), propuesta.getIdOrigen(),
                            propuesta.getIdsDestino(), propuesta.getPeriodoDestino(), conciliacion.getPeriodo(),
                            partidaRepo.buscarPorConciliacion(conciliacion.getId()))
                    .huella().equals(propuesta.getHuella());
        } catch (IllegalArgumentException | IllegalStateException e) {
            vigente = false;
        }
        if (!vigente) {
            return decidir(propuesta, PropuestaAgente.OBSOLETA, idUsuario);
        }

        // Primero se reserva la decisión: un segundo clic ya no la encuentra pendiente.
        // Si aplicar falla, la transacción deshace también este cambio.
        PropuestaAgente aplicada = decidir(propuesta, PropuestaAgente.APLICADA, idUsuario);
        if (PropuestaAgente.PROXIMO_MES.equals(propuesta.getTipo())) {
            cierreUseCase.arrastrarPartida(propuesta.getIdOrigen(), propuesta.getPeriodoDestino(), idUsuario);
        } else if (PropuestaAgente.GASTO_BANCARIO.equals(propuesta.getTipo())) {
            // Una propuesta puede traer varios gastos: cada partida se marca por separado.
            List<Long> ids = new java.util.ArrayList<>();
            ids.add(propuesta.getIdOrigen());
            ids.addAll(propuesta.getIdsDestino());
            for (Long id : ids) {
                cierreUseCase.cruzarPartidas(propuesta.getIdConciliacion(), id, List.of(), propuesta.getTipo());
            }
        } else {
            cierreUseCase.cruzarPartidas(propuesta.getIdConciliacion(), propuesta.getIdOrigen(),
                    propuesta.getIdsDestino(), propuesta.getTipo());
        }
        return aplicada;
    }

    private PropuestaAgente crear(PropuestaAgente propuesta, Long empresaId, Long idUsuario) {
        try {
            HerramientasAgente.exigirCuentaLibre(cuentaRepo, conciliacionRepo, empresaId,
                    propuesta.getIdCuenta(), propuesta.getPeriodoDestino());
        } catch (IllegalArgumentException | IllegalStateException | RecursoNoEncontradoException e) {
            return decidir(propuesta, PropuestaAgente.OBSOLETA, idUsuario);
        }
        PropuestaAgente aplicada = decidir(propuesta, PropuestaAgente.APLICADA, idUsuario);
        Conciliacion nueva = conciliacionUseCase.iniciar(
                propuesta.getPeriodoDestino(), idUsuario, propuesta.getIdCuenta(), empresaId);
        propuestaRepo.asignarConciliacion(propuesta.getId(), nueva.getId());
        return aplicada.withIdConciliacion(nueva.getId());
    }

    @Override
    @Transactional
    public PropuestaAgente rechazar(Long idPropuesta, int version, Long empresaId, Long idUsuario,
                                    Set<Permiso> permisos) {
        PropuestaAgente propuesta = pendiente(idPropuesta, version, empresaId, idUsuario);
        exigirPermiso(propuesta, permisos);
        return decidir(propuesta, PropuestaAgente.RECHAZADA, idUsuario);
    }

    /** Crear una conciliación exige CREAR_CONCILIACION; cruces, gastos y arrastres, APROBAR_CONCILIACION. */
    private void exigirPermiso(PropuestaAgente propuesta, Set<Permiso> permisos) {
        Permiso necesario = PropuestaAgente.CREAR_CONCILIACION.equals(propuesta.getTipo())
                ? Permiso.CREAR_CONCILIACION : Permiso.APROBAR_CONCILIACION;
        if (permisos == null || !permisos.contains(necesario)) {
            throw new IllegalStateException("No tiene permiso para decidir esta propuesta");
        }
    }

    private PropuestaAgente pendiente(Long id, int version, Long empresaId, Long idUsuario) {
        PropuestaAgente propuesta = propuestaRepo.buscarPorId(id)
                .filter(p -> Objects.equals(p.getEmpresaId(), empresaId))
                // La de otra persona se trata como inexistente
                .filter(p -> Objects.equals(p.getIdUsuarioCreador(), idUsuario))
                .orElseThrow(() -> new RecursoNoEncontradoException("Propuesta no encontrada: " + id));
        if (!PropuestaAgente.PENDIENTE.equals(propuesta.getEstado()) || propuesta.getVersion() != version) {
            throw yaDecidida();
        }
        return propuesta;
    }

    private PropuestaAgente decidir(PropuestaAgente propuesta, String estado, Long idUsuario) {
        if (!propuestaRepo.decidir(propuesta.getId(), propuesta.getVersion(), estado, idUsuario)) {
            throw yaDecidida();
        }
        return propuesta.withEstado(estado).withVersion(propuesta.getVersion() + 1).withIdUsuarioDecide(idUsuario);
    }

    private IllegalStateException yaDecidida() {
        return new IllegalStateException("La propuesta ya fue decidida o cambió. Actualice la pantalla.");
    }

    private Conciliacion conciliacion(Long id, Long empresaId) {
        return conciliacionRepo.buscarPorId(id)
                .filter(c -> Objects.equals(c.getEmpresaId(), empresaId))
                .orElseThrow(() -> new RecursoNoEncontradoException("Conciliación no encontrada: " + id));
    }
}
