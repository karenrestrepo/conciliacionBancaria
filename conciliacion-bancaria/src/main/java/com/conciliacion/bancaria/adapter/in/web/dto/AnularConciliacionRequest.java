package com.conciliacion.bancaria.adapter.in.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class AnularConciliacionRequest {

    @NotBlank(message = "Indique el motivo de la anulación")
    @Size(max = 500, message = "El motivo no puede superar 500 caracteres")
    private String motivo;
}
