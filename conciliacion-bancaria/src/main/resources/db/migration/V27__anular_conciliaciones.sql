-- V27: anular conciliaciones (en cualquier estado) conservando su historial, y pasar a revisión
-- las que se quedaron en borrador con ambos archivos ya cargados.

ALTER TABLE conciliaciones
    MODIFY COLUMN estado ENUM('BORRADOR','EN_REVISION','CERRADA','ANULADA') NOT NULL DEFAULT 'BORRADOR',
    ADD COLUMN motivo_anulacion    VARCHAR(500) NULL,
    ADD COLUMN id_usuario_anulador BIGINT       NULL,
    ADD COLUMN ts_anulacion        DATETIME     NULL,
    ADD CONSTRAINT fk_conc_anulador FOREIGN KEY (id_usuario_anulador) REFERENCES usuarios(id);

-- La unicidad (empresa, período, cuenta) solo aplica a las no anuladas. Igual que en V23, se
-- usa una columna generada: vale NULL en las anuladas y los NULL no chocan en un índice único.
ALTER TABLE conciliaciones
    ADD COLUMN activa_unica TINYINT
        GENERATED ALWAYS AS (CASE WHEN estado = 'ANULADA' THEN NULL ELSE 1 END) VIRTUAL;

ALTER TABLE conciliaciones
    ADD CONSTRAINT uq_conciliacion_activa
        UNIQUE (empresa_id, periodo, id_cuenta, activa_unica),
    DROP INDEX uq_conciliacion_empresa_periodo_cuenta;

UPDATE conciliaciones c
SET c.estado = 'EN_REVISION'
WHERE c.estado = 'BORRADOR'
  AND EXISTS (SELECT 1 FROM movimientos_bancarios b WHERE b.id_conciliacion = c.id)
  AND EXISTS (SELECT 1 FROM movimientos_contables m WHERE m.id_conciliacion = c.id);
