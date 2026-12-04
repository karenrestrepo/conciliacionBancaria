-- Una propuesta puede incluir cientos de partidas (p. ej. todos los gastos bancarios del extracto):
-- VARCHAR(200) solo alcanzaba para unas 30.
ALTER TABLE agente_propuestas MODIFY ids_destino TEXT NULL;
