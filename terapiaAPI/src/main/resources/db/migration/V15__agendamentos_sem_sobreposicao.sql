-- Duas sessoes ativas nao podem ocupar o mesmo intervalo de tempo.
--
-- O indice unico parcial da V13 so cobre sessoes com o MESMO horario de inicio.
-- A checagem de sobreposicao (inicio/duracao) feita no AgendamentoService roda
-- em memoria e nao serializa requisicoes simultaneas: 09:00-10:00 e 09:30-10:30
-- enviadas ao mesmo tempo passavam as duas. Esta restricao de exclusao fecha o
-- caso no banco, onde a concorrencia e resolvida de fato.
--
-- O intervalo e semiaberto [inicio, fim): uma sessao que termina as 10:00 nao
-- conflita com a que comeca as 10:00. CANCELADO libera o horario, igual a
-- regra do servico. Nao precisa de btree_gist: so ha operador && sobre intervalo.
--
-- ATENCAO ao aplicar em um banco com dados: se ja existirem duas sessoes ativas
-- sobrepostas, esta migration falha (de proposito, sem alterar nada). Antes de
-- publicar, rode a consulta de verificacao descrita em "Banco" no README.
ALTER TABLE agendamentos
    ADD CONSTRAINT ex_agendamentos_sem_sobreposicao
    EXCLUDE USING gist (
        tsrange((data + hora), (data + hora + (duracao * INTERVAL '1 minute')), '[)') WITH &&
    )
    WHERE (status <> 'CANCELADO');
