-- V29: el chat puede crear conciliaciones (con confirmación) y entregar reportes

ALTER TABLE agente_propuestas
    MODIFY id_conciliacion BIGINT NULL,   -- vacío mientras la conciliación no se ha creado
    MODIFY id_origen       BIGINT NULL,
    ADD    id_cuenta       BIGINT NULL;

ALTER TABLE agente_interacciones
    ADD adjuntos VARCHAR(2000) NULL;      -- reportes entregados, para repetir la misma respuesta
