CREATE TABLE pacotes (
    id                  UUID           PRIMARY KEY DEFAULT gen_random_uuid(),
    cliente_id          UUID           NOT NULL,
    total_sessoes       INTEGER        NOT NULL,
    sessoes_realizadas  INTEGER        NOT NULL DEFAULT 0,
    valor_total         NUMERIC(10, 2) NOT NULL,
    descricao           VARCHAR(255),
    ativo               BOOLEAN        NOT NULL DEFAULT TRUE,
    created_at          TIMESTAMP      NOT NULL DEFAULT now(),

    CONSTRAINT fk_pacotes_cliente FOREIGN KEY (cliente_id) REFERENCES clientes (id),
    CONSTRAINT ck_pacotes_total_sessoes CHECK (total_sessoes > 0),
    CONSTRAINT ck_pacotes_valor_total CHECK (valor_total >= 0),
    -- Nunca consumir mais sessoes do que o pacote contratou.
    CONSTRAINT ck_pacotes_sessoes_realizadas CHECK (sessoes_realizadas BETWEEN 0 AND total_sessoes)
);

-- Um cliente pode ter historico de pacotes encerrados, mas so um ativo por vez:
-- e o pacote ativo que o lancamento do tipo PACOTE consome.
CREATE UNIQUE INDEX uq_pacotes_cliente_ativo ON pacotes (cliente_id) WHERE ativo;
