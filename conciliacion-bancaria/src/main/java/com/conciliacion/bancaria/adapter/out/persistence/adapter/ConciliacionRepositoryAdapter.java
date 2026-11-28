package com.conciliacion.bancaria.adapter.out.persistence.adapter;

import com.conciliacion.bancaria.adapter.out.persistence.entity.ConciliacionEntity;
import com.conciliacion.bancaria.adapter.out.persistence.entity.CuentaEntity;
import com.conciliacion.bancaria.adapter.out.persistence.repository.BancoJpaRepository;
import com.conciliacion.bancaria.adapter.out.persistence.repository.ConciliacionJpaRepository;
import com.conciliacion.bancaria.adapter.out.persistence.repository.CuentaJpaRepository;
import com.conciliacion.bancaria.domain.exception.RecursoNoEncontradoException;
import com.conciliacion.bancaria.domain.model.Conciliacion;
import com.conciliacion.bancaria.domain.port.out.ConciliacionRepositoryPort;
import com.conciliacion.bancaria.shared.EstadoConciliacion;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

@Component
@RequiredArgsConstructor
public class ConciliacionRepositoryAdapter implements ConciliacionRepositoryPort {

    private final ConciliacionJpaRepository jpaRepository;
    private final CuentaJpaRepository cuentaJpaRepository;
    private final BancoJpaRepository bancoJpaRepository;

    @Override
    public Conciliacion guardar(Conciliacion conciliacion) {
        var entity = ConciliacionMapper.toEntity(conciliacion);
        return enrich(jpaRepository.save(entity));
    }

    @Override
    public Optional<Conciliacion> buscarPorId(Long id) {
        return jpaRepository.findById(id).map(this::enrich);
    }

    @Override
    public Optional<Conciliacion> buscarActivaPorPeriodoYCuenta(String periodo, Long idCuenta) {
        return jpaRepository.findFirstByPeriodoAndIdCuentaAndEstadoNot(periodo, idCuenta, EstadoConciliacion.ANULADA)
                .map(this::enrich);
    }

    @Override
    public List<Conciliacion> buscarPorUsuarioCreador(Long idUsuario) {
        return jpaRepository.findByIdUsuarioCreador(idUsuario).stream()
                .map(this::enrich)
                .toList();
    }

    @Override
    public List<Conciliacion> buscarPorEmpresa(Long empresaId) {
        return jpaRepository.findByEmpresaIdOrderByTsCreacionDesc(empresaId).stream()
                .map(this::enrich)
                .toList();
    }

    @Override
    public boolean existePorPeriodoYCuenta(String periodo, Long idCuenta) {
        return jpaRepository.existsByPeriodoAndIdCuentaAndEstadoNot(
                periodo, idCuenta, EstadoConciliacion.ANULADA);
    }

    @Override
    public EstadoConciliacion obtenerEstado(Long id) {
        return jpaRepository.findEstadoById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException(
                        "Conciliación no encontrada: " + id));
    }

    @Override
    public Long obtenerIdCuentaPorConciliacion(Long idConciliacion) {
        return jpaRepository.findById(idConciliacion)
                .map(ConciliacionEntity::getIdCuenta)
                .orElseThrow(() -> new RecursoNoEncontradoException(
                        "Conciliación no encontrada: " + idConciliacion));
    }

    @Override
    public boolean esAuxiliarConjunto(Long idConciliacion) {
        return jpaRepository.findById(idConciliacion)
                .flatMap(e -> cuentaJpaRepository.findById(e.getIdCuenta()))
                .map(c -> Boolean.TRUE.equals(c.getAuxiliarConjunto()))
                .orElse(false);
    }

    /** Resuelve cuenta → banco para construir el dominio enriquecido */
    private Conciliacion enrich(ConciliacionEntity e) {
        String numeroCuenta = null;
        String tipoCuenta = null;
        Long idBanco = null;
        String nombreBanco = null;

        Optional<CuentaEntity> cuenta = cuentaJpaRepository.findById(e.getIdCuenta());
        if (cuenta.isPresent()) {
            CuentaEntity c = cuenta.get();
            numeroCuenta = c.getNumeroCuenta();
            tipoCuenta = c.getTipo() != null ? c.getTipo().name() : null;
            idBanco = c.getIdBanco();
            nombreBanco = bancoJpaRepository.findById(c.getIdBanco())
                    .map(b -> b.getNombre())
                    .orElse(null);
        }

        return ConciliacionMapper.toDomain(e, numeroCuenta, tipoCuenta, idBanco, nombreBanco);
    }
}
