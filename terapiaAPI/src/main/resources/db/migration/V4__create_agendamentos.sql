CREATE TABLE agendamentos (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    cliente_id    UUID         NOT NULL,
    data          DATE         NOT NULL,
    hora          TIME         NOT NULL,
    duracao       INTEGER      NOT NULL,
    tipo_terapia  VARCHAR(100) NOT NULL,
    status        VARCHAR(20)  NOT NULL DEFAULT 'AGENDADO',
    created_at    TIMESTAMP    NOT NULL DEFAULT now(),

    CONSTRAINT fk_agendamentos_cliente FOREIGN KEY (cliente_id) REFERENCES clientes (id),
    CONSTRAINT ck_agendamentos_status CHECK (status IN ('AGENDADO', 'CONCLUIDO', 'CANCELADO')),
    CONSTRAINT ck_agendamentos_duracao CHECK (duracao > 0)
);

-- Visualizacoes por dia e por mes filtram por intervalo de data.
CREATE INDEX idx_agendamentos_data ON agendamentos (data, hora);
CREATE INDEX idx_agendamentos_cliente ON agendamentos (cliente_id);
