package com.conciliacion.bancaria.domain.port.out;

import com.conciliacion.bancaria.domain.model.HerramientaAgente;
import com.conciliacion.bancaria.domain.model.RespuestaModelo;

import java.util.List;
import java.util.Map;

public interface ModeloAgentePort {

    RespuestaModelo responder(String instrucciones, List<Map<String, Object>> mensajes,
                              List<HerramientaAgente> herramientas);

    /** "simulado" o "claude", para el registro. */
    String proveedor();
}
