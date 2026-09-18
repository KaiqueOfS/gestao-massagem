CREATE TABLE clientes (
    id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    nome              VARCHAR(150) NOT NULL,
    data_nascimento   DATE,
    telefone          VARCHAR(20),
    email             VARCHAR(150),
    sexo              VARCHAR(20),
    profissao         VARCHAR(100),
    queixa_principal  TEXT,
    condicoes_saude   TEXT,
    medicamentos      TEXT,
    observacoes       TEXT,
    tipo_atendimento  VARCHAR(20)  NOT NULL DEFAULT 'AVULSO',
    created_at        TIMESTAMP    NOT NULL DEFAULT now(),

    CONSTRAINT ck_clientes_tipo_atendimento CHECK (tipo_atendimento IN ('AVULSO', 'PACOTE')),
    CONSTRAINT ck_clientes_sexo CHECK (sexo IS NULL OR sexo IN ('FEMININO', 'MASCULINO', 'OUTRO'))
);

-- Suporta a busca por nome da listagem de clientes (ILIKE com lower()).
CREATE INDEX idx_clientes_nome ON clientes (lower(nome));
