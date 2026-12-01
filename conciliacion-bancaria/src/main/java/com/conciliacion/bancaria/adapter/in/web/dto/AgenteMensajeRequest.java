package com.conciliacion.bancaria.adapter.in.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Data
public class AgenteMensajeRequest {

    @NotBlank
    @Size(max = 64)
    @Pattern(regexp = "[A-Za-z0-9-]+")
    private String idMensaje;

    @NotBlank(message = "Escriba un mensaje")
    @Size(max = 2000)
    private String mensaje;

    private Long idConciliacion;

    @Size(max = 40)
    private List<Turno> historial;

    @Data
    public static class Turno {
        private String rol;
        private String texto;
    }
}
