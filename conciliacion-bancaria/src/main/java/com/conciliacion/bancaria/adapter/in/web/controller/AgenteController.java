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
    @PreAuthorize("hasAuthority('PERM_VER_CONCILIACIONES')")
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
                request.getMensaje().trim(), request.getIdConciliacion(), historial, permisosActuales()));
        return ResponseEntity.ok(ApiResponse.ok(respuesta));
    }

    @GetMapping("/conciliaciones/{idConciliacion}/propuestas")
    @PreAuthorize("hasAuthority('PERM_VER_CONCILIACIONES')")
    public ResponseEntity<ApiResponse<List<PropuestaAgente>>> propuestas(
            @PathVariable Long idConciliacion, @AuthenticationPrincipal String email) {
        return ResponseEntity.ok(ApiResponse.ok(propuestaUseCase.listar(
                idConciliacion, empresaIdActual(), idUsuario(email))));
    }

    @PostMapping("/propuestas/{id}/confirmar")
    @PreAuthorize("hasAnyAuthority('PERM_APROBAR_CONCILIACION','PERM_CREAR_CONCILIACION')")
    public ResponseEntity<ApiResponse<PropuestaAgente>> confirmar(
            @PathVariable Long id, @Valid @RequestBody DecisionPropuestaRequest request,
            @AuthenticationPrincipal String email) {
        PropuestaAgente propuesta = propuestaUseCase.confirmar(
                id, request.getVersion(), empresaIdActual(), idUsuario(email), permisosActuales());
        String mensaje = PropuestaAgente.OBSOLETA.equals(propuesta.getEstado())
                ? "Los datos cambiaron: la propuesta no se aplicó" : "Propuesta aplicada";
        return ResponseEntity.ok(ApiResponse.ok(mensaje, propuesta));
    }

    @PostMapping("/propuestas/{id}/rechazar")
    @PreAuthorize("hasAnyAuthority('PERM_APROBAR_CONCILIACION','PERM_CREAR_CONCILIACION')")
    public ResponseEntity<ApiResponse<PropuestaAgente>> rechazar(
            @PathVariable Long id, @Valid @RequestBody DecisionPropuestaRequest request,
            @AuthenticationPrincipal String email) {
        return ResponseEntity.ok(ApiResponse.ok("Propuesta rechazada", propuestaUseCase.rechazar(
                id, request.getVersion(), empresaIdActual(), idUsuario(email), permisosActuales())));
    }

    // ── Archivos del chat ────────────────────────────────────────────────────

    @PostMapping("/conciliaciones/{idConciliacion}/archivos")
    @PreAuthorize("hasAuthority('PERM_CARGAR_ARCHIVOS')")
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
    @PreAuthorize("hasAuthority('PERM_CARGAR_ARCHIVOS')")
    public ResponseEntity<ApiResponse<ArchivoChatUseCase.Resultado>> confirmarArchivo(
            @PathVariable String token, @AuthenticationPrincipal String email) {
        return ResponseEntity.ok(ApiResponse.ok(archivoUseCase.confirmar(persona(email), token)));
    }

    @PostMapping("/archivos/{token}/descartar")
    @PreAuthorize("hasAuthority('PERM_CARGAR_ARCHIVOS')")
    public ResponseEntity<ApiResponse<String>> descartarArchivo(
            @PathVariable String token, @AuthenticationPrincipal String email) {
        archivoUseCase.descartar(persona(email), token);
        return ResponseEntity.ok(ApiResponse.ok("Lectura descartada", token));
    }

    @GetMapping("/conciliaciones/{idConciliacion}/pendientes.pdf")
    @PreAuthorize("hasAuthority('PERM_VER_MOVIMIENTOS')")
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
        return new ArchivoChatUseCase.Persona(empresaIdActual(), idUsuario(email), rolActual(), permisosActuales());
    }

    /** Permisos vigentes de la sesión (el filtro JWT los lee de la BD en cada petición). */
    private java.util.Set<com.conciliacion.bancaria.shared.Permiso> permisosActuales() {
        var set = java.util.EnumSet.noneOf(com.conciliacion.bancaria.shared.Permiso.class);
        org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication()
                .getAuthorities().forEach(a -> {
                    if (a.getAuthority().startsWith("PERM_")) {
                        set.add(com.conciliacion.bancaria.shared.Permiso.valueOf(a.getAuthority().substring(5)));
                    }
                });
        return set;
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
