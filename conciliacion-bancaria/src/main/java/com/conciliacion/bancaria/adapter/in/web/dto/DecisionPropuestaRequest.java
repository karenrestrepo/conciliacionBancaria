package com.conciliacion.bancaria.adapter.in.web.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class DecisionPropuestaRequest {

    /** Versión que la persona tenía en pantalla. */
    @NotNull
    private Integer version;
}
