package com.conciliacion.bancaria.application.usecase;

import com.conciliacion.bancaria.domain.port.in.VinculacionTelegramUseCase;
import com.conciliacion.bancaria.domain.port.out.VinculoTelegramPort;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class VinculacionTelegramUseCaseImpl implements VinculacionTelegramUseCase {

    static final int MAXIMO_INTENTOS = 5;
    private static final int LARGO = 10;
    /** Sin letras ni números que se confundan (0/O, 1/I/L). */
    private static final String LETRAS = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";

    private final VinculoTelegramPort vinculos;
    private final Clock reloj;
    private final SecureRandom azar = new SecureRandom();
    private final Map<Long, Fallos> fallos = new ConcurrentHashMap<>();

    private record Fallos(int cantidad, LocalDateTime desde) {}

    @Autowired
    public VinculacionTelegramUseCaseImpl(VinculoTelegramPort vinculos) {
        this(vinculos, Clock.systemDefaultZone());
    }

    VinculacionTelegramUseCaseImpl(VinculoTelegramPort vinculos, Clock reloj) {
        this.vinculos = vinculos;
        this.reloj = reloj;
    }

    @Override
    @Transactional
    public String generarCodigo(Long idUsuario) {
        StringBuilder codigo = new StringBuilder(LARGO);
        for (int i = 0; i < LARGO; i++) {
            codigo.append(LETRAS.charAt(azar.nextInt(LETRAS.length())));
        }
        vinculos.guardarCodigo(idUsuario, huella(codigo.toString()),
                ahora().plusMinutes(MINUTOS_VIGENCIA));
        return codigo.toString();
    }

    @Override
    @Transactional
    public boolean vincular(long idTelegram, String codigo) {
        Fallos previos = fallos.get(idTelegram);
        if (previos != null && previos.desde().plusMinutes(MINUTOS_VIGENCIA).isBefore(ahora())) {
            fallos.remove(idTelegram);
            previos = null;
        }
        if (previos != null && previos.cantidad() >= MAXIMO_INTENTOS) {
            throw new IllegalStateException("Demasiados intentos. Espere unos minutos.");
        }
        String limpio = codigo == null ? "" : codigo.trim().toUpperCase(Locale.ROOT);
        if (vinculos.canjear(huella(limpio), idTelegram, ahora()).isPresent()) {
            fallos.remove(idTelegram);
            return true;
        }
        fallos.merge(idTelegram, new Fallos(1, ahora()),
                (a, b) -> new Fallos(a.cantidad() + 1, a.desde()));
        return false;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Long> usuarioDe(long idTelegram) {
        return vinculos.usuarioDe(idTelegram);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean vinculado(Long idUsuario) {
        return vinculos.vinculado(idUsuario);
    }

    @Override
    @Transactional
    public void desvincular(Long idUsuario) {
        vinculos.eliminar(idUsuario);
    }

    private LocalDateTime ahora() {
        return LocalDateTime.now(reloj);
    }

    private static String huella(String codigo) {
        try {
            byte[] resumen = MessageDigest.getInstance("SHA-256")
                    .digest(codigo.getBytes(StandardCharsets.UTF_8));
            return String.format("%064x", new java.math.BigInteger(1, resumen));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 no disponible", e);
        }
    }
}
