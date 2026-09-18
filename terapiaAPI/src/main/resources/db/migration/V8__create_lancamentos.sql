CREATE TABLE lancamentos (
    id               UUID           PRIMARY KEY DEFAULT gen_random_uuid(),
    agendamento_id   UUID           NOT NULL,
    cliente_id       UUID           NOT NULL,
    pacote_id        UUID,
    valor            NUMERIC(10, 2) NOT NULL,
    forma_pagamento  VARCHAR(20)    NOT NULL,
    status           VARCHAR(20)    NOT NULL DEFAULT 'PENDENTE',
    tipo             VARCHAR(20)    NOT NULL,
    created_at       TIMESTAMP      NOT NULL DEFAULT now(),

    CONSTRAINT fk_lancamentos_agendamento FOREIGN KEY (agendamento_id) REFERENCES agendamentos (id),
    CONSTRAINT fk_lancamentos_cliente FOREIGN KEY (cliente_id) REFERENCES clientes (id),
    CONSTRAINT fk_lancamentos_pacote FOREIGN KEY (pacote_id) REFERENCES pacotes (id),
    CONSTRAINT ck_lancamentos_forma_pagamento CHECK (forma_pagamento IN ('PIX', 'CARTAO', 'DINHEIRO')),
    CONSTRAINT ck_lancamentos_status CHECK (status IN ('PAGO', 'PENDENTE')),
    CONSTRAINT ck_lancamentos_tipo CHECK (tipo IN ('AVULSO', 'PACOTE')),
    CONSTRAINT ck_lancamentos_valor CHECK (valor >= 0),
    -- Regra de negocio no banco: lancamento PACOTE exige pacote vinculado,
    -- lancamento AVULSO nao pode ter pacote.
    CONSTRAINT ck_lancamentos_pacote_por_tipo CHECK (
        (tipo = 'PACOTE' AND pacote_id IS NOT NULL)
        OR (tipo = 'AVULSO' AND pacote_id IS NULL)
    )
);

-- Cada sessao gera um unico lancamento.
CREATE UNIQUE INDEX uq_lancamentos_agendamento ON lancamentos (agendamento_id);
-- Resumo mensal agrega por periodo e status.
CREATE INDEX idx_lancamentos_created_at ON lancamentos (created_at);
CREATE INDEX idx_lancamentos_cliente ON lancamentos (cliente_id);
