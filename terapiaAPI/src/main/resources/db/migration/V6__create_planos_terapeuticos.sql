CREATE TABLE planos_terapeuticos (
    id                      UUID      PRIMARY KEY DEFAULT gen_random_uuid(),
    cliente_id              UUID      NOT NULL,
    queixa_principal        TEXT      NOT NULL,
    nivel_dor               INTEGER   NOT NULL,
    frequencia_recomendada  VARCHAR(100),
    terapia_indicada        VARCHAR(150),
    metas                   TEXT,
    plano_texto             TEXT,
    created_at              TIMESTAMP NOT NULL DEFAULT now(),

    CONSTRAINT fk_planos_cliente FOREIGN KEY (cliente_id) REFERENCES clientes (id),
    CONSTRAINT ck_planos_nivel_dor CHECK (nivel_dor BETWEEN 0 AND 10)
);

CREATE INDEX idx_planos_cliente ON planos_terapeuticos (cliente_id, created_at DESC);
