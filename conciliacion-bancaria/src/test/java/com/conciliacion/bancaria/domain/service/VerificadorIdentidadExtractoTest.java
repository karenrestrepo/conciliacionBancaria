package com.conciliacion.bancaria.domain.service;

import com.conciliacion.bancaria.domain.model.LecturaExtracto;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class VerificadorIdentidadExtractoTest {

    private final VerificadorIdentidadExtracto verificador = new VerificadorIdentidadExtracto();

    private LecturaExtracto lectura(String banco, String cuenta) {
        LecturaExtracto l = new LecturaExtracto();
        l.setNombreBanco(banco);
        l.setNumeroCuenta(cuenta);
        return l;
    }

    @Test
    void coincideConNombreParcialYCuentaEnmascarada() {
        assertThat(verificador.verificar(lectura("Banco de Bogotá S.A.", "XXXX1234"),
                "Banco de Bogota", "5550001234", true)).isEmpty();
    }

    @Test
    void avisaCuandoDifiereElBanco() {
        assertThat(verificador.verificar(lectura("Davivienda", "1234"), "Bancolombia", "1234", true))
                .hasSize(1);
    }

    @Test
    void avisaCuandoDifiereLaCuenta() {
        assertThat(verificador.verificar(lectura("Bancolombia", "9999"), "Bancolombia", "1234", true))
                .hasSize(1);
    }

    @Test
    void avisaCuandoFaltanLosDatos() {
        assertThat(verificador.verificar(lectura(null, null), "Bancolombia", "1234", true)).hasSize(1);
    }

    @Test
    void sinDatosEnLaConciliacionNoHayConQueComparar() {
        assertThat(verificador.verificar(lectura(null, null), null, null, true)).isEmpty();
    }

    @Test
    void conAuxiliarConjuntoNoComparaCuenta() {
        assertThat(verificador.verificar(lectura("Bancolombia", "9999"), "Bancolombia", "1234", false))
                .isEmpty();
    }
}
