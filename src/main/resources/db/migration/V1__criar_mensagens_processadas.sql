-- Idempotência do consumidor de video.processar: um comando já processado é ignorado.
CREATE TABLE mensagens_processadas (
    message_id    VARCHAR(64) PRIMARY KEY,
    processada_em TIMESTAMPTZ NOT NULL
);
