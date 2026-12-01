-- V30: cada persona vincula su Telegram desde la aplicación

CREATE TABLE telegram_vinculos (
    id_usuario     BIGINT   NOT NULL PRIMARY KEY,
    id_telegram    BIGINT   NULL,
    codigo         CHAR(64) NULL,          -- huella del código; el código no se guarda
    codigo_expira  DATETIME NULL,
    ts_vinculacion DATETIME NULL,
    CONSTRAINT uq_telegram_id      UNIQUE (id_telegram),
    CONSTRAINT uq_telegram_codigo  UNIQUE (codigo),
    CONSTRAINT fk_telegram_usuario FOREIGN KEY (id_usuario) REFERENCES usuarios(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
