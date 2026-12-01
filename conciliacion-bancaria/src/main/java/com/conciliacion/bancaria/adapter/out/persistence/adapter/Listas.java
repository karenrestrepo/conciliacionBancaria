package com.conciliacion.bancaria.adapter.out.persistence.adapter;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/** Listas cortas guardadas como texto separado por comas. */
final class Listas {

    private Listas() {
    }

    static String unir(List<?> lista) {
        return lista == null ? "" : lista.stream().map(String::valueOf).collect(Collectors.joining(","));
    }

    static List<String> textos(String valor) {
        return valor == null || valor.isBlank() ? List.of() : Arrays.asList(valor.split(","));
    }

    static List<Long> numeros(String valor) {
        return textos(valor).stream().map(Long::valueOf).toList();
    }
}
