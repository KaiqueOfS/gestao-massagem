-- Quando o lancamento foi marcado como pago.
--
-- Trilha informativa: NAO muda a regra financeira. "Recebido" e "A receber"
-- continuam por competencia (data da sessao, coluna 'data'), como descrito no
-- README. Antes desta coluna, alternar PAGO/PENDENTE nao deixava rastro.
--
-- Lancamentos ja pagos ficam com pago_em NULL (data desconhecida): inventar uma
-- data seria pior do que admitir que nao foi registrada.
ALTER TABLE lancamentos ADD COLUMN pago_em DATE;

ALTER TABLE lancamentos
    ADD CONSTRAINT ck_lancamentos_pago_em
    CHECK (pago_em IS NULL OR status = 'PAGO');
