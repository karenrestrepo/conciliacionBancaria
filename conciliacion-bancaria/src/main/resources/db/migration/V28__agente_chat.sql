-- V28: registro del agente y propuestas que requieren confirmación

CREATE TABLE agente_interacciones (
    id               BIGINT AUTO_INCREMENT PRIMARY KEY,
    empresa_id       BIGINT        NOT NULL,
    id_usuario       BIGINT        NOT NULL,
    id_mensaje       VARCHAR(64)   NOT NULL,   -- lo pone la pantalla; evita repetir el trabajo
    id_conciliacion  BIGINT        NULL,
    mensaje          VARCHAR(2000) NOT NULL,
    respuesta        TEXT          NULL,
    estado           VARCHAR(20)   NOT NULL,
    proveedor        VARCHAR(20)   NOT NULL,
    modelo           VARCHAR(80)   NULL,
    tokens_entrada   BIGINT        NOT NULL DEFAULT 0,
    tokens_salida    BIGINT        NOT NULL DEFAULT 0,
    herramientas     TEXT          NULL,
    propuestas       VARCHAR(500)  NULL,
    duracion_ms      BIGINT        NULL,
    ts_creacion      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_agente_mensaje UNIQUE (empresa_id, id_usuario, id_mensaje),
    CONSTRAINT fk_agente_int_usuario FOREIGN KEY (id_usuario) REFERENCES usuarios(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE agente_propuestas (
    id                 BIGINT AUTO_INCREMENT PRIMARY KEY,
    empresa_id         BIGINT        NOT NULL,
    id_conciliacion    BIGINT        NOT NULL,
    tipo               VARCHAR(20)   NOT NULL,
    id_origen          BIGINT        NOT NULL,
    ids_destino        VARCHAR(200)  NULL,
    periodo_destino    VARCHAR(7)    NULL,
    explicacion        VARCHAR(500)  NULL,
    resumen            TEXT          NOT NULL,
    diferencia         DECIMAL(18,2) NULL,
    huella             TEXT          NOT NULL,
    estado             VARCHAR(20)   NOT NULL,
    version            INT           NOT NULL DEFAULT 1,
    id_usuario_creador BIGINT        NOT NULL,
    id_usuario_decide  BIGINT        NULL,
    ts_creacion        DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    ts_decision        DATETIME      NULL,
    CONSTRAINT fk_agente_prop_conc    FOREIGN KEY (id_conciliacion)    REFERENCES conciliaciones(id),
    CONSTRAINT fk_agente_prop_creador FOREIGN KEY (id_usuario_creador) REFERENCES usuarios(id),
    CONSTRAINT fk_agente_prop_decide  FOREIGN KEY (id_usuario_decide)  REFERENCES usuarios(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE INDEX idx_agente_prop_conc ON agente_propuestas(id_conciliacion);
