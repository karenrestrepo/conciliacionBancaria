package com.conciliacion.bancaria.adapter.out.persistence.adapter;

import com.conciliacion.bancaria.domain.model.PropuestaAgente;
import com.conciliacion.bancaria.domain.port.out.PropuestaAgentePort;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Component;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Component
@RequiredArgsConstructor
public class PropuestaAgenteRepositoryAdapter implements PropuestaAgentePort {

    private static final String INSERTAR = """
            INSERT INTO agente_propuestas (empresa_id, id_conciliacion, tipo, id_origen, ids_destino,
                periodo_destino, explicacion, resumen, diferencia, huella, estado, version, id_usuario_creador,
                id_cuenta)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""";

    private static final RowMapper<PropuestaAgente> FILA = (rs, n) -> {
        Timestamp decision = rs.getTimestamp("ts_decision");
        long decide = rs.getLong("id_usuario_decide");
        Long idDecide = rs.wasNull() ? null : decide;
        return PropuestaAgente.builder()
                .id(rs.getLong("id"))
                .empresaId(rs.getLong("empresa_id"))
                .idConciliacion(rs.getObject("id_conciliacion") == null ? null : rs.getLong("id_conciliacion"))
                .idCuenta(rs.getObject("id_cuenta") == null ? null : rs.getLong("id_cuenta"))
                .tipo(rs.getString("tipo"))
                .idOrigen(rs.getObject("id_origen") == null ? null : rs.getLong("id_origen"))
                .idsDestino(Listas.numeros(rs.getString("ids_destino")))
                .periodoDestino(rs.getString("periodo_destino"))
                .explicacion(rs.getString("explicacion"))
                .resumen(rs.getString("resumen"))
                .diferencia(rs.getBigDecimal("diferencia"))
                .huella(rs.getString("huella"))
                .estado(rs.getString("estado"))
                .version(rs.getInt("version"))
                .idUsuarioCreador(rs.getLong("id_usuario_creador"))
                .idUsuarioDecide(idDecide)
                .tsCreacion(rs.getTimestamp("ts_creacion").toLocalDateTime())
                .tsDecision(decision == null ? null : decision.toLocalDateTime())
                .build();
    };

    private final JdbcTemplate jdbc;

    @Override
    public PropuestaAgente guardar(PropuestaAgente p) {
        var clave = new GeneratedKeyHolder();
        jdbc.update(conexion -> {
            PreparedStatement sentencia = conexion.prepareStatement(INSERTAR, Statement.RETURN_GENERATED_KEYS);
            Object[] valores = {p.getEmpresaId(), p.getIdConciliacion(), p.getTipo(), p.getIdOrigen(),
                    Listas.unir(p.getIdsDestino()), p.getPeriodoDestino(), p.getExplicacion(), p.getResumen(),
                    p.getDiferencia(), p.getHuella(), p.getEstado(), p.getVersion(), p.getIdUsuarioCreador(),
                    p.getIdCuenta()};
            for (int i = 0; i < valores.length; i++) {
                sentencia.setObject(i + 1, valores[i]);
            }
            return sentencia;
        }, clave);
        return p.withId(Objects.requireNonNull(clave.getKey()).longValue());
    }

    @Override
    public Optional<PropuestaAgente> buscarPorId(Long id) {
        return jdbc.query("SELECT * FROM agente_propuestas WHERE id = ?", FILA, id).stream().findFirst();
    }

    @Override
    public List<PropuestaAgente> buscarPorConciliacion(Long idConciliacion) {
        return jdbc.query("SELECT * FROM agente_propuestas WHERE id_conciliacion = ? ORDER BY id",
                FILA, idConciliacion);
    }

    @Override
    public Optional<PropuestaAgente> buscarCreacionPendiente(Long empresaId, Long idUsuario, String huella) {
        return jdbc.query("""
                SELECT * FROM agente_propuestas
                WHERE empresa_id = ? AND id_usuario_creador = ? AND tipo = 'CREAR_CONCILIACION'
                    AND estado = 'PENDIENTE' AND huella = ?""",
                FILA, empresaId, idUsuario, huella).stream().findFirst();
    }

    @Override
    public void asignarConciliacion(Long idPropuesta, Long idConciliacion) {
        jdbc.update("UPDATE agente_propuestas SET id_conciliacion = ? WHERE id = ?", idConciliacion, idPropuesta);
    }

    @Override
    public boolean decidir(Long id, int version, String nuevoEstado, Long idUsuario) {
        return jdbc.update("""
                UPDATE agente_propuestas
                SET estado = ?, version = version + 1, id_usuario_decide = ?, ts_decision = CURRENT_TIMESTAMP
                WHERE id = ? AND version = ? AND estado = 'PENDIENTE'""",
                nuevoEstado, idUsuario, id, version) == 1;
    }
}
