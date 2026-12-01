package com.conciliacion.bancaria.adapter.in.web.controller;

import com.conciliacion.bancaria.adapter.in.web.dto.AgenteMensajeRequest;
import com.conciliacion.bancaria.adapter.in.web.dto.ApiResponse;
import com.conciliacion.bancaria.adapter.in.web.dto.DecisionPropuestaRequest;
import com.conciliacion.bancaria.adapter.out.persistence.repository.UsuarioJpaRepository;
import com.conciliacion.bancaria.domain.exception.RecursoNoEncontradoException;
import com.conciliacion.bancaria.domain.model.PropuestaAgente;
import com.conciliacion.bancaria.domain.exception.CsvValidationException;
import com.conciliacion.bancaria.domain.model.ArchivoGenerado;
import com.conciliacion.bancaria.domain.model.FiltrosReporte;
import com.conciliacion.bancaria.domain.port.in.ArchivoChatUseCase;
import com.conciliacion.bancaria.domain.port.in.ReportePendientesUseCase;
import com.conciliacion.bancaria.domain.port.in.AgenteUseCase;
import com.conciliacion.bancaria.domain.port.in.PropuestaAgenteUseCase;
import com.conciliacion.bancaria.shared.Rol;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MultipartFile;
import java.io.IOException;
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
    private final ArchivoChatUseCase archivoUseCase;
    private final ReportePendientesUseCase reporteUseCase;

    @PostMapping("/mensajes")
    @PreAuthorize("hasAnyRole('AUXILIAR','CONTADOR','FINANZAS','ADMIN')")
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
    @PreAuthorize("hasAnyRole('AUXILIAR','CONTADOR','FINANZAS','ADMIN')")
    public ResponseEntity<ApiResponse<List<PropuestaAgente>>> propuestas(
            @PathVariable Long idConciliacion, @AuthenticationPrincipal String email) {
        return ResponseEntity.ok(ApiResponse.ok(propuestaUseCase.listar(
                idConciliacion, empresaIdActual(), idUsuario(email))));
    }

    @PostMapping("/propuestas/{id}/confirmar")
    @PreAuthorize("hasAnyRole('CONTADOR','ADMIN')")
    public ResponseEntity<ApiResponse<PropuestaAgente>> confirmar(
            @PathVariable Long id, @Valid @RequestBody DecisionPropuestaRequest request,
            @AuthenticationPrincipal String email) {
        PropuestaAgente propuesta = propuestaUseCase.confirmar(
                id, request.getVersion(), empresaIdActual(), idUsuario(email));
        String mensaje = PropuestaAgente.OBSOLETA.equals(propuesta.getEstado())
                ? "Los datos cambiaron: la propuesta no se aplicó" : "Propuesta aplicada";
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

    // ── Archivos del chat ────────────────────────────────────────────────────

    @PostMapping("/conciliaciones/{idConciliacion}/archivos")
    @PreAuthorize("hasAnyRole('CONTADOR','ADMIN')")
    public ResponseEntity<ApiResponse<ArchivoChatUseCase.Resultado>> cargarArchivo(
            @PathVariable Long idConciliacion, @RequestParam("tipo") ArchivoChatUseCase.Tipo tipo,
            @RequestParam("archivo") MultipartFile archivo, @AuthenticationPrincipal String email) {
        try {
            return ResponseEntity.ok(ApiResponse.ok(archivoUseCase.cargar(
                    persona(email), idConciliacion, tipo, archivo.getBytes())));
        } catch (IOException e) {
            throw new CsvValidationException("No se pudo leer el archivo subido");
        }
    }

    @PostMapping("/archivos/{token}/confirmar")
    @PreAuthorize("hasAnyRole('CONTADOR','ADMIN')")
    public ResponseEntity<ApiResponse<ArchivoChatUseCase.Resultado>> confirmarArchivo(
            @PathVariable String token, @AuthenticationPrincipal String email) {
        return ResponseEntity.ok(ApiResponse.ok(archivoUseCase.confirmar(persona(email), token)));
    }

    @PostMapping("/archivos/{token}/descartar")
    @PreAuthorize("hasAnyRole('CONTADOR','ADMIN')")
    public ResponseEntity<ApiResponse<String>> descartarArchivo(
            @PathVariable String token, @AuthenticationPrincipal String email) {
        archivoUseCase.descartar(persona(email), token);
        return ResponseEntity.ok(ApiResponse.ok("Lectura descartada", token));
    }

    @GetMapping("/conciliaciones/{idConciliacion}/pendientes.pdf")
    @PreAuthorize("hasAnyRole('AUXILIAR','CONTADOR','FINANZAS','ADMIN')")
    public ResponseEntity<byte[]> pdfPendientes(
            @PathVariable Long idConciliacion,
            @RequestParam(required = false) String origen,
            @RequestParam(required = false) String tipoMovimiento,
            @RequestParam(defaultValue = "false") boolean incluirAnteriores) {
        ArchivoGenerado archivo = reporteUseCase.generar(idConciliacion, empresaIdActual(),
                new FiltrosReporte(origen, tipoMovimiento, incluirAnteriores));
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + archivo.nombre() + "\"")
                .body(archivo.contenido());
    }

    private ArchivoChatUseCase.Persona persona(String email) {
        return new ArchivoChatUseCase.Persona(empresaIdActual(), idUsuario(email), rolActual());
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
