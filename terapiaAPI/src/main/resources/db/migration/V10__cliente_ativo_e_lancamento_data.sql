-- 1. Situacao do cliente (Ativo / Inativo na listagem da proposta).
--    Nao ha exclusao fisica de cliente com historico: inativar preserva
--    agendamentos, prontuarios e lancamentos ja registrados.
ALTER TABLE clientes
    ADD COLUMN ativo BOOLEAN NOT NULL DEFAULT TRUE;

-- 2. Data de competencia do lancamento.
--    O resumo mensal precisa agregar pela data da SESSAO, nao pela data em
--    que a linha foi inserida no banco: um lancamento registrado com atraso
--    pertence ao mes do atendimento. created_at continua existindo como
--    trilha de auditoria.
ALTER TABLE lancamentos
    ADD COLUMN data DATE;

UPDATE lancamentos l
   SET data = a.data
  FROM agendamentos a
 WHERE a.id = l.agendamento_id
   AND l.data IS NULL;

ALTER TABLE lancamentos
    ALTER COLUMN data SET NOT NULL;

DROP INDEX IF EXISTS idx_lancamentos_created_at;
CREATE INDEX idx_lancamentos_data ON lancamentos (data, status);
