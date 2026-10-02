package com.terapia.api.agendamentos;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AgendamentoRepository extends JpaRepository<Agendamento, UUID> {

    /**
     * Listagem da agenda. Todos os filtros sao opcionais e combinaveis:
     * um unico metodo evita a explosao combinatoria de queries por filtro.
     *
     * Ordem cronologica crescente: a agenda e lida de cima para baixo,
     * do proximo horario em diante.
     */
    @Query("""
            SELECT a FROM Agendamento a JOIN FETCH a.cliente c
             WHERE (cast(:inicio as LocalDate) IS NULL OR a.data >= :inicio)
               AND (cast(:fim as LocalDate) IS NULL OR a.data <= :fim)
               AND (cast(:status as String) IS NULL OR a.status = :status)
               AND (cast(:clienteId as String) IS NULL OR c.id = :clienteId)
             ORDER BY a.data, a.hora
            """)
    List<Agendamento> buscar(@Param("inicio") LocalDate inicio,
            @Param("fim") LocalDate fim,
            @Param("status") StatusAgendamento status,
            @Param("clienteId") UUID clienteId);

    @Query("SELECT a FROM Agendamento a JOIN FETCH a.cliente WHERE a.id = :id")
    Optional<Agendamento> findByIdComCliente(@Param("id") UUID id);

    /**
     * Agendamentos do dia que ocupam horario de fato (CANCELADO nao ocupa).
     * A sobreposicao e calculada no service porque depende de hora + duracao,
     * aritmetica que o JPQL nao expressa de forma portavel.
     */
    @Query("""
            SELECT a FROM Agendamento a
             WHERE a.data = :data
               AND a.status <> com.terapia.api.agendamentos.StatusAgendamento.CANCELADO
            """)
    List<Agendamento> findOcupandoHorarioNaData(@Param("data") LocalDate data);

    /**
     * Serializa as escritas da agenda dentro da transacao (lock consultivo do
     * Postgres, liberado no commit ou rollback).
     *
     * A checagem de sobreposicao do servico le as sessoes do dia e decide; sem
     * isto, duas requisicoes simultaneas liam o mesmo estado e passavam as
     * duas. A restricao de exclusao (V15) barra a segunda, mas o Postgres a
     * resolve com um deadlock quando as duas escrevem ao mesmo tempo — e o
     * perdedor virava erro 500. Com o lock, a segunda requisicao espera a
     * primeira terminar, ENXERGA a sessao dela e recebe o 409 normal com a
     * mensagem de conflito. A restricao continua como segunda defesa.
     *
     * Custo irrelevante: ha uma terapeuta, e escrita na agenda e rara.
     */
    @Query(value = "SELECT count(*) FROM (SELECT pg_advisory_xact_lock(4157001)) travado", nativeQuery = true)
    long travarAgenda();

    boolean existsByClienteId(UUID clienteId);

    @Query("""
            SELECT count(a) FROM Agendamento a
             WHERE a.data BETWEEN :inicio AND :fim
               AND a.status = :status
            """)
    long contarPorPeriodoEStatus(@Param("inicio") LocalDate inicio,
            @Param("fim") LocalDate fim,
            @Param("status") StatusAgendamento status);

    /** Proximos atendimentos a partir de uma data, para o dashboard. */
    @Query("""
            SELECT a FROM Agendamento a JOIN FETCH a.cliente
             WHERE a.data >= :apartirDe
               AND a.status = com.terapia.api.agendamentos.StatusAgendamento.AGENDADO
             ORDER BY a.data, a.hora
            """)
    List<Agendamento> findProximos(@Param("apartirDe") LocalDate apartirDe,
            org.springframework.data.domain.Pageable pageable);

    /** Sessoes concluidas que ainda nao tem prontuario: pendencia real de registro clinico. */
    @Query("""
            SELECT count(a) FROM Agendamento a
             WHERE a.status = com.terapia.api.agendamentos.StatusAgendamento.CONCLUIDO
               AND NOT EXISTS (SELECT 1 FROM Prontuario p WHERE p.agendamento = a)
            """)
    long contarConcluidosSemProntuario();

    /**
     * As mesmas pendencias, listadas: o numero sozinho nao diz qual sessao
     * registrar. Mais antigas primeiro — quanto mais tempo passa, mais o
     * registro depende de memoria.
     */
    @Query("""
            SELECT a FROM Agendamento a JOIN FETCH a.cliente
             WHERE a.status = com.terapia.api.agendamentos.StatusAgendamento.CONCLUIDO
               AND NOT EXISTS (SELECT 1 FROM Prontuario p WHERE p.agendamento = a)
             ORDER BY a.data, a.hora
            """)
    List<Agendamento> findConcluidosSemProntuario(org.springframework.data.domain.Pageable pageable);
}
