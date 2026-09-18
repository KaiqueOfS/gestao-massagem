-- Refresh tokens ficam no banco (e nao apenas assinados como o access token)
-- porque precisam ser revogaveis: logout e rotacao invalidam o token anterior
-- imediatamente, sem esperar expirar.
--
-- Guardamos apenas o SHA-256 do token, nunca o valor bruto: se o banco
-- vazar, os tokens armazenados nao servem para autenticar.
CREATE TABLE refresh_tokens (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    usuario_id  UUID         NOT NULL,
    token_hash  VARCHAR(64)  NOT NULL,
    expira_em   TIMESTAMP    NOT NULL,
    revogado_em TIMESTAMP,
    created_at  TIMESTAMP    NOT NULL DEFAULT now(),

    CONSTRAINT fk_refresh_tokens_usuario FOREIGN KEY (usuario_id) REFERENCES usuarios (id) ON DELETE CASCADE,
    CONSTRAINT uq_refresh_tokens_hash UNIQUE (token_hash)
);

CREATE INDEX idx_refresh_tokens_usuario ON refresh_tokens (usuario_id);
