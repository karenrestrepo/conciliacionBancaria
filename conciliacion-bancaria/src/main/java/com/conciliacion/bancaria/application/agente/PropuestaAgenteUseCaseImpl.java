package com.conciliacion.bancaria.application.agente;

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

    @Override
    @Transactional(readOnly = true)
    public List<PropuestaAgente> listar(Long idConciliacion, Long empresaId) {
        conciliacion(idConciliacion, empresaId);
        return propuestaRepo.buscarPorConciliacion(idConciliacion);
    }

    @Override
    @Transactional
    public PropuestaAgente confirmar(Long idPropuesta, int version, Long empresaId, Long idUsuario) {
        PropuestaAgente propuesta = pendiente(idPropuesta, version, empresaId);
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
        } else {
            cierreUseCase.cruzarPartidas(propuesta.getIdConciliacion(), propuesta.getIdOrigen(),
                    propuesta.getIdsDestino(), propuesta.getTipo());
        }
        return aplicada;
    }

    @Override
    @Transactional
    public PropuestaAgente rechazar(Long idPropuesta, int version, Long empresaId, Long idUsuario) {
        return decidir(pendiente(idPropuesta, version, empresaId), PropuestaAgente.RECHAZADA, idUsuario);
    }

    private PropuestaAgente pendiente(Long id, int version, Long empresaId) {
        PropuestaAgente propuesta = propuestaRepo.buscarPorId(id)
                .filter(p -> Objects.equals(p.getEmpresaId(), empresaId))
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
