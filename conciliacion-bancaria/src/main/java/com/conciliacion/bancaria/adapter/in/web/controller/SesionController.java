package com.conciliacion.bancaria.adapter.in.web.controller;

import com.conciliacion.bancaria.adapter.in.web.dto.ApiResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/** Rol y permisos vigentes de la sesión, tal como los tiene hoy el usuario en la base de datos. */
@RestController
@RequestMapping("/api/v1/sesion")
public class SesionController {

    @GetMapping("/permisos")
    public ResponseEntity<ApiResponse<Map<String, Object>>> permisos(Authentication auth) {
        List<String> permisos = auth.getAuthorities().stream()
                .map(a -> a.getAuthority())
                .filter(a -> a.startsWith("PERM_"))
                .map(a -> a.substring(5)).sorted().toList();
        String rol = auth.getAuthorities().stream()
                .map(a -> a.getAuthority()).filter(a -> a.startsWith("ROLE_"))
                .map(a -> a.substring(5)).findFirst().orElse("");
        return ResponseEntity.ok(ApiResponse.ok(Map.<String, Object>of("rol", rol, "permisos", permisos)));
    }
}
