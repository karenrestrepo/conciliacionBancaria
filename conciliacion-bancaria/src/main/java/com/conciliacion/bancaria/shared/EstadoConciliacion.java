package com.conciliacion.bancaria.shared;

public enum EstadoConciliacion {
    BORRADOR,
    EN_REVISION,
    CERRADA,
    /** Se conserva como historial; no admite cambios y libera el período. */
    ANULADA
}