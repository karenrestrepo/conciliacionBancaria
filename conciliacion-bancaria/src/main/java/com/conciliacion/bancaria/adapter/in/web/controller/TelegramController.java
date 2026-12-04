package com.conciliacion.bancaria.adapter.in.web.controller;

import com.conciliacion.bancaria.adapter.in.telegram.TelegramCliente;
import com.conciliacion.bancaria.adapter.in.web.dto.ApiResponse;
import com.conciliacion.bancaria.adapter.out.persistence.repository.UsuarioJpaRepository;
import com.conciliacion.bancaria.domain.exception.RecursoNoEncontradoException;
import com.conciliacion.bancaria.domain.port.in.VinculacionTelegramUseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** Cada persona vincula o desvincula solo su propia cuenta: el usuario sale de la sesión. */
@RestController
@RequestMapping("/api/v1/agente/telegram")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('AUXILIAR','CONTADOR','FINANZAS','ADMIN')")
public class TelegramController {

    public record Estado(boolean disponible, boolean vinculado) {}

    public record Codigo(String codigo, String enlace, int minutos) {}

    private final VinculacionTelegramUseCase vinculacion;
    private final UsuarioJpaRepository usuarioRepo;
    /** Solo existe si hay token configurado. */
    private final ObjectProvider<TelegramCliente> telegram;

    @GetMapping
    public ResponseEntity<ApiResponse<Estado>> estado(@AuthenticationPrincipal String email) {
        return ResponseEntity.ok(ApiResponse.ok(new Estado(telegram.getIfAvailable() != null,
                vinculacion.vinculado(idUsuario(email)))));
    }

    @PostMapping("/codigo")
    public ResponseEntity<ApiResponse<Codigo>> codigo(@AuthenticationPrincipal String email) {
        TelegramCliente cliente = telegram.getIfAvailable();
        if (cliente == null) {
            throw new IllegalStateException("El chat de Telegram no está configurado en el servidor");
        }
        String bot = cliente.nombreUsuario();
        String codigo = vinculacion.generarCodigo(idUsuario(email));
        return ResponseEntity.ok(ApiResponse.ok(new Codigo(codigo,
                "https://t.me/" + bot + "?start=" + codigo, VinculacionTelegramUseCase.MINUTOS_VIGENCIA)));
    }

    @DeleteMapping
    public ResponseEntity<ApiResponse<Estado>> desvincular(@AuthenticationPrincipal String email) {
        vinculacion.desvincular(idUsuario(email));
        return ResponseEntity.ok(ApiResponse.ok("Telegram desvinculado",
                new Estado(telegram.getIfAvailable() != null, false)));
    }

    private Long idUsuario(String email) {
        return usuarioRepo.findByEmail(email).map(u -> u.getId())
                .orElseThrow(() -> new RecursoNoEncontradoException("Usuario no encontrado"));
    }
}
