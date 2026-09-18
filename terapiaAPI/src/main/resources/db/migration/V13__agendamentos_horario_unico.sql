-- Rede de seguranca contra duplo envio na agenda.
--
-- A sobreposicao de horarios e calculada no service (depende de hora +
-- duracao, aritmetica que o JPQL nao expressa de forma portavel). Essa
-- checagem, porem, e feita em memoria: duas requisicoes simultaneas passam
-- as duas e gravam duas sessoes no mesmo horario. Foi reproduzido em
-- auditoria disparando seis criacoes paralelas — duas foram gravadas.
--
-- Este indice fecha o caso realista: o duplo clique reenvia o MESMO horario.
-- Sessoes canceladas ficam de fora porque nao ocupam a agenda.
--
-- Se esta migration falhar em um banco ja existente, ha sessoes duplicadas
-- gravadas antes dela. Liste-as e decida o que fazer com cada uma antes de
-- repetir:
--   SELECT data, hora, count(*) FROM agendamentos
--    WHERE status <> 'CANCELADO' GROUP BY data, hora HAVING count(*) > 1;
CREATE UNIQUE INDEX uq_agendamentos_horario_ocupado
    ON agendamentos (data, hora)
 WHERE status <> 'CANCELADO';
