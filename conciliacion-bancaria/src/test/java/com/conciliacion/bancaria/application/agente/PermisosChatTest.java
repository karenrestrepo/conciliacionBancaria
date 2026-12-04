package com.conciliacion.bancaria.application.agente;

import com.conciliacion.bancaria.domain.model.HerramientaAgente;
import com.conciliacion.bancaria.domain.port.in.ArchivoChatUseCase.Persona;
import com.conciliacion.bancaria.domain.port.in.ReportePendientesUseCase;
import com.conciliacion.bancaria.domain.port.out.*;
import com.conciliacion.bancaria.shared.Permiso;
import com.conciliacion.bancaria.shared.Rol;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class PermisosChatTest {

    private final HerramientasAgente herramientas = new HerramientasAgente(
            mock(ConciliacionRepositoryPort.class), mock(PartidaRepositoryPort.class),
            mock(PropuestaAgentePort.class), mock(CuentaRepositoryPort.class),
            mock(ReportePendientesUseCase.class));

    private List<String> nombres(EnumSet<Permiso> permisos) {
        return herramientas.definiciones(Rol.AUXILIAR, permisos).stream().map(HerramientaAgente::nombre).toList();
    }

    @Test
    void sinPermisosNoHayHerramientas() {
        assertThat(nombres(EnumSet.noneOf(Permiso.class))).isEmpty();
    }

    @Test
    void lasHerramientasSiguenALosPermisosEditados() {
        // Un auxiliar al que el administrador le dio APROBAR puede proponer cruces
        assertThat(nombres(EnumSet.of(Permiso.VER_CONCILIACIONES, Permiso.VER_MOVIMIENTOS, Permiso.APROBAR_CONCILIACION)))
                .contains("listar_pendientes", "proponer_cruce").doesNotContain("proponer_nueva_conciliacion");
        // Y un contador sin VER_MOVIMIENTOS no ve partidas
        assertThat(nombres(EnumSet.of(Permiso.VER_CONCILIACIONES, Permiso.CREAR_CONCILIACION)))
                .contains("listar_conciliaciones", "proponer_nueva_conciliacion")
                .doesNotContain("listar_pendientes", "generar_pdf_pendientes", "proponer_cruce");
    }

    @Test
    void personaTraePermisosDelRolSiNoSeIndican() {
        assertThat(new Persona(1L, 2L, Rol.FINANZAS).permisos())
                .containsExactlyInAnyOrder(Permiso.VER_CONCILIACIONES, Permiso.VER_MOVIMIENTOS);
    }
}
