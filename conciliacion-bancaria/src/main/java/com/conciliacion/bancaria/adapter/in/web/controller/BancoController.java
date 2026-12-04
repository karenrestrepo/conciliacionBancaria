package com.conciliacion.bancaria.adapter.in.web.controller;

import com.conciliacion.bancaria.adapter.in.web.dto.ApiResponse;
import com.conciliacion.bancaria.adapter.in.web.dto.BancoRequest;
import com.conciliacion.bancaria.adapter.in.web.dto.BancoResponse;
import com.conciliacion.bancaria.domain.model.Banco;
import com.conciliacion.bancaria.domain.port.in.BancoUseCase;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/bancos")
@RequiredArgsConstructor
public class BancoController {

    private final BancoUseCase bancoUseCase;

    @GetMapping
    @PreAuthorize("hasAnyAuthority('PERM_VER_CONCILIACIONES','PERM_GESTIONAR_BANCOS','PERM_GESTIONAR_EXTRACTOS')")
    public ResponseEntity<ApiResponse<List<BancoResponse>>> listar() {
        List<BancoResponse> lista = bancoUseCase.listarActivos(empresaIdActual()).stream()
                .map(this::toResponse)
                .toList();
        return ResponseEntity.ok(ApiResponse.ok(lista));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('PERM_GESTIONAR_BANCOS')")
    public ResponseEntity<ApiResponse<BancoResponse>> crear(
            @Valid @RequestBody BancoRequest request) {
        Banco banco = bancoUseCase.crear(request.getNombre(), request.getCodigo(), empresaIdActual());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Banco creado", toResponse(banco)));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('PERM_GESTIONAR_BANCOS')")
    public ResponseEntity<ApiResponse<Void>> eliminar(@PathVariable Long id) {
        bancoUseCase.desactivar(id);
        return ResponseEntity.ok(ApiResponse.ok("Banco eliminado", null));
    }

    private Long empresaIdActual() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getDetails() instanceof Long id) return id;
        return null;
    }

    private BancoResponse toResponse(Banco b) {
        return BancoResponse.builder()
                .id(b.getId())
                .nombre(b.getNombre())
                .codigo(b.getCodigo())
                .activo(b.getActivo())
                .tsCreacion(b.getTsCreacion())
                .build();
    }
}
