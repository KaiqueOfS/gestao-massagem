-- Usuaria unica do sistema (a terapeuta). Nao existe cadastro publico: o
-- primeiro registro e criado pelo UsuarioBootstrapRunner a partir de
-- variaveis de ambiente, nunca por migration (senha fora do repositorio).
CREATE TABLE usuarios (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    nome        VARCHAR(150) NOT NULL,
    email       VARCHAR(150) NOT NULL,
    senha_hash  VARCHAR(255) NOT NULL,
    created_at  TIMESTAMP    NOT NULL DEFAULT now(),

    CONSTRAINT uq_usuarios_email UNIQUE (email)
);
