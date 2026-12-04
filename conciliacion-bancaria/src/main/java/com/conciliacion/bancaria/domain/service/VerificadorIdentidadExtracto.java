package com.conciliacion.bancaria.domain.service;

import com.conciliacion.bancaria.domain.model.LecturaExtracto;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Compara el banco y la cuenta que declara un extracto con los de la conciliación.
 * No bloquea nada: devuelve avisos para que la persona decida si continúa o sube otro archivo.
 */
public class VerificadorIdentidadExtracto {

    private static final Set<String> PALABRAS_SUELTAS =
            Set.of("banco", "de", "la", "el", "s", "a", "sa", "sas", "ltda", "cia");

    /**
     * @param bancoEsperado   nombre del banco de la conciliación (puede faltar)
     * @param cuentaEsperada  número de cuenta de la conciliación (puede faltar)
     * @param compararCuenta  false si la conciliación agrupa varias tarjetas y no hay una cuenta única
     * @return avisos para el usuario; vacío si coincide o si no hay con qué comparar
     */
    public List<String> verificar(LecturaExtracto lectura, String bancoEsperado,
                                  String cuentaEsperada, boolean compararCuenta) {
        boolean hayBanco = !vacio(bancoEsperado);
        String cuentaEsp = soloDigitos(cuentaEsperada);
        boolean hayCuenta = compararCuenta && !cuentaEsp.isEmpty();
        if (!hayBanco && !hayCuenta) return List.of();

        String bancoLeido = lectura.getNombreBanco();
        String cuentaLeida = soloDigitos(cuentaDeclarada(lectura));

        boolean bancoFalta = hayBanco && vacio(bancoLeido);
        boolean bancoDifiere = hayBanco && !bancoFalta && !mismoBanco(bancoEsperado, bancoLeido);
        boolean cuentaFalta = hayCuenta && cuentaLeida.isEmpty();
        boolean cuentaDifiere = hayCuenta && !cuentaFalta && !mismaCuenta(cuentaEsp, cuentaLeida);
        boolean cuentaCoincide = hayCuenta && !cuentaFalta && !cuentaDifiere;

        List<String> avisos = new ArrayList<>();
        if (bancoDifiere) {
            avisos.add("El extracto parece ser del banco «" + bancoLeido.trim()
                    + "», pero la conciliación es de «" + bancoEsperado.trim() + "».");
        }
        if (cuentaDifiere) {
            avisos.add("El número de cuenta del extracto (termina en " + terminacion(cuentaLeida)
                    + ") no coincide con el de la conciliación (termina en " + terminacion(cuentaEsp) + ").");
        }
        if (!bancoDifiere && !cuentaDifiere) {
            if (bancoFalta && cuentaFalta) {
                avisos.add("No se pudo comprobar que el extracto sea de esta cuenta: "
                        + "en el archivo no aparece el banco ni el número de cuenta.");
            } else if (cuentaFalta) {
                avisos.add("No se encontró el número de cuenta en el archivo; "
                        + "no se pudo comprobar que sea de esta cuenta.");
            } else if (bancoFalta && !cuentaCoincide) {
                avisos.add("No se encontró el nombre del banco en el archivo; "
                        + "no se pudo comprobar que sea de este banco.");
            }
        }
        return avisos;
    }

    private String cuentaDeclarada(LecturaExtracto lectura) {
        if (!vacio(lectura.getNumeroCuenta())) return lectura.getNumeroCuenta();
        return lectura.getUltimosDigitosTarjeta();
    }

    static boolean mismoBanco(String esperado, String leido) {
        String a = compacto(esperado);
        String b = compacto(leido);
        if (a.isEmpty() || b.isEmpty()) return false;
        return a.contains(b) || b.contains(a);
    }

    static boolean mismaCuenta(String esperada, String leida) {
        return esperada.endsWith(leida) || leida.endsWith(esperada)
                || terminacion(esperada).equals(terminacion(leida));
    }

    private static String terminacion(String digitos) {
        return digitos.length() > 4 ? digitos.substring(digitos.length() - 4) : digitos;
    }

    private static String compacto(String nombre) {
        if (nombre == null) return "";
        String limpio = Normalizer.normalize(nombre, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase()
                .replaceAll("[^a-z0-9 ]", " ");
        StringBuilder sin = new StringBuilder();
        StringBuilder todo = new StringBuilder();
        for (String palabra : limpio.trim().split("\\s+")) {
            if (palabra.isEmpty()) continue;
            todo.append(palabra);
            if (!PALABRAS_SUELTAS.contains(palabra)) sin.append(palabra);
        }
        return sin.length() > 0 ? sin.toString() : todo.toString();
    }

    private static String soloDigitos(String texto) {
        return texto == null ? "" : texto.replaceAll("\\D", "");
    }

    private static boolean vacio(String texto) {
        return texto == null || texto.isBlank();
    }
}
