package com.conciliacion.bancaria.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import com.conciliacion.bancaria.adapter.out.persistence.repository.UsuarioJpaRepository;
import com.conciliacion.bancaria.shared.Permiso;
import com.conciliacion.bancaria.shared.Rol;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

@Component
@RequiredArgsConstructor
public class JwtAuthFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final UsuarioJpaRepository usuarioRepo;

    /** Los endpoints públicos (login, registro) no deben fallar por un token viejo que el navegador aún guarde. */
    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return request.getRequestURI().startsWith("/api/v1/auth/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain)
            throws ServletException, IOException {

        String authHeader = request.getHeader("Authorization");

        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            filterChain.doFilter(request, response);
            return;
        }

        String token = authHeader.substring(7);

        if (!jwtService.esValido(token)) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            return;
        }

        String email = jwtService.extraerEmail(token);
        Long empresaId = jwtService.extraerEmpresaId(token);

        // Rol y permisos se leen de la BD en cada petición: si el administrador
        // los cambia (o desactiva al usuario) el efecto es inmediato.
        var usuario = usuarioRepo.findByEmail(email).orElse(null);
        if (usuario == null || !Boolean.TRUE.equals(usuario.getActivo())) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            return;
        }
        Rol rol = usuario.getRol();
        List<GrantedAuthority> autoridades = new ArrayList<>();
        autoridades.add(new SimpleGrantedAuthority("ROLE_" + rol));
        boolean todos = rol == Rol.ADMIN;
        if (todos) {
            for (Permiso p : Permiso.values()) autoridades.add(new SimpleGrantedAuthority("PERM_" + p));
        } else {
            for (var up : usuario.getPermisos()) {
                autoridades.add(new SimpleGrantedAuthority("PERM_" + up.getPermiso()));
            }
        }

        var auth = new UsernamePasswordAuthenticationToken(email, null, autoridades);
        // Almacenar empresaId en los detalles para acceso en controladores
        auth.setDetails(empresaId);

        SecurityContextHolder.getContext().setAuthentication(auth);
        filterChain.doFilter(request, response);
    }
}
