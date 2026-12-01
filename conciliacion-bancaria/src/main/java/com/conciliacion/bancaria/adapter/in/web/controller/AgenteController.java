package com.conciliacion.bancaria.adapter.in.web.controller;

import com.conciliacion.bancaria.adapter.in.web.dto.AgenteMensajeRequest;
import com.conciliacion.bancaria.adapter.in.web.dto.ApiResponse;
import com.conciliacion.bancaria.adapter.in.web.dto.DecisionPropuestaRequest;
import com.conciliacion.bancaria.adapter.out.persistence.repository.UsuarioJpaRepository;
import com.conciliacion.bancaria.domain.exception.RecursoNoEncontradoException;
import com.conciliacion.bancaria.domain.model.PropuestaAgente;
import com.conciliacion.bancaria.domain.port.in.AgenteUseCase;
import com.conciliacion.bancaria.domain.port.in.PropuestaAgenteUseCase;
import com.conciliacion.bancaria.shared.Rol;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/agente")
@RequiredArgsConstructor
public class AgenteController {

    private final AgenteUseCase agenteUseCase;
    private final PropuestaAgenteUseCase propuestaUseCase;
    private final UsuarioJpaRepository usuarioRepo;

    @PostMapping("/mensajes")
    @PreAuthorize("hasAnyRole('CONTADOR','FINANZAS','ADMIN')")
    public ResponseEntity<ApiResponse<AgenteUseCase.Respuesta>> conversar(
            @Valid @RequestBody AgenteMensajeRequest request,
            @AuthenticationPrincipal String email) {
        List<AgenteUseCase.Turno> historial = request.getHistorial() == null ? List.of()
                : request.getHistorial().stream()
                        .map(t -> new AgenteUseCase.Turno(t.getRol(), t.getTexto()))
                        .toList();
        // El usuario, la empresa y el rol salen de la sesión, nunca de la petición.
        var respuesta = agenteUseCase.conversar(new AgenteUseCase.Solicitud(
                empresaIdActual(), idUsuario(email), rolActual(), request.getIdMensaje(),
                request.getMensaje().trim(), request.getIdConciliacion(), historial));
        return ResponseEntity.ok(ApiResponse.ok(respuesta));
    }

    @GetMapping("/conciliaciones/{idConciliacion}/propuestas")
    @PreAuthorize("hasAnyRole('CONTADOR','FINANZAS','ADMIN')")
    public ResponseEntity<ApiResponse<List<PropuestaAgente>>> propuestas(@PathVariable Long idConciliacion) {
        return ResponseEntity.ok(ApiResponse.ok(propuestaUseCase.listar(idConciliacion, empresaIdActual())));
    }

    @PostMapping("/propuestas/{id}/confirmar")
    @PreAuthorize("hasAnyRole('CONTADOR','ADMIN')")
    public ResponseEntity<ApiResponse<PropuestaAgente>> confirmar(
            @PathVariable Long id, @Valid @RequestBody DecisionPropuestaRequest request,
            @AuthenticationPrincipal String email) {
        PropuestaAgente propuesta = propuestaUseCase.confirmar(
                id, request.getVersion(), empresaIdActual(), idUsuario(email));
        String mensaje = PropuestaAgente.OBSOLETA.equals(propuesta.getEstado())
                ? "Las partidas cambiaron: la propuesta no se aplicó" : "Propuesta aplicada";
        return ResponseEntity.ok(ApiResponse.ok(mensaje, propuesta));
    }

    @PostMapping("/propuestas/{id}/rechazar")
    @PreAuthorize("hasAnyRole('CONTADOR','ADMIN')")
    public ResponseEntity<ApiResponse<PropuestaAgente>> rechazar(
            @PathVariable Long id, @Valid @RequestBody DecisionPropuestaRequest request,
            @AuthenticationPrincipal String email) {
        return ResponseEntity.ok(ApiResponse.ok("Propuesta rechazada", propuestaUseCase.rechazar(
                id, request.getVersion(), empresaIdActual(), idUsuario(email))));
    }

    private Long idUsuario(String email) {
        return usuarioRepo.findByEmail(email).map(u -> u.getId())
                .orElseThrow(() -> new RecursoNoEncontradoException("Usuario no encontrado"));
    }

    private Long empresaIdActual() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getDetails() instanceof Long id ? id : null;
    }

    private Rol rolActual() {
        return SecurityContextHolder.getContext().getAuthentication().getAuthorities().stream()
                .map(a -> Rol.valueOf(a.getAuthority().replace("ROLE_", "")))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("El usuario no tiene un rol"));
    }
}
