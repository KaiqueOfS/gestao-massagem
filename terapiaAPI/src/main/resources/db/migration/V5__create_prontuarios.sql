-- Um prontuario por agendamento (a regra "so pode ser criado se o
-- agendamento estiver CONCLUIDO" e validada no service; a unicidade abaixo
-- e a rede de seguranca contra requisicoes concorrentes).
CREATE TABLE prontuarios (
    id                          UUID      PRIMARY KEY DEFAULT gen_random_uuid(),
    agendamento_id              UUID      NOT NULL,
    queixa_paciente             TEXT,
    terapia_realizada           TEXT,
    tecnicas_utilizadas         TEXT,
    musculos_trabalhados        TEXT,
    materiais_utilizados        TEXT,
    feedback_pre                TEXT,
    feedback_pos                TEXT,
    relato_terapeuta            TEXT,
    observacoes_proxima_sessao  TEXT,
    duracao                     INTEGER,
    created_at                  TIMESTAMP NOT NULL DEFAULT now(),

    CONSTRAINT fk_prontuarios_agendamento FOREIGN KEY (agendamento_id) REFERENCES agendamentos (id),
    CONSTRAINT uq_prontuarios_agendamento UNIQUE (agendamento_id),
    CONSTRAINT ck_prontuarios_duracao CHECK (duracao IS NULL OR duracao > 0)
);
