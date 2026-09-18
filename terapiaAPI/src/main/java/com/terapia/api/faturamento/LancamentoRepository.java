package com.terapia.api.faturamento;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LancamentoRepository extends JpaRepository<Lancamento, UUID> {

    @Query("""
            SELECT l FROM Lancamento l
              JOIN FETCH l.cliente
              JOIN FETCH l.agendamento
              LEFT JOIN FETCH l.pacote
             WHERE l.id = :id
            """)
    Optional<Lancamento> findByIdCompleto(@Param("id") UUID id);

    boolean existsByAgendamentoId(UUID agendamentoId);

    @Query("""
            SELECT l FROM Lancamento l
              JOIN FETCH l.cliente c
              JOIN FETCH l.agendamento
              LEFT JOIN FETCH l.pacote
             WHERE (cast(:inicio as LocalDate) IS NULL OR l.data >= :inicio)
               AND (cast(:fim as LocalDate) IS NULL OR l.data <= :fim)
               AND (cast(:status as String) IS NULL OR l.status = :status)
               AND (cast(:clienteId as String) IS NULL OR c.id = :clienteId)
             ORDER BY l.data DESC, l.createdAt DESC
            """)
    List<Lancamento> buscar(@Param("inicio") LocalDate inicio,
            @Param("fim") LocalDate fim,
            @Param("status") StatusLancamento status,
            @Param("clienteId") UUID clienteId);

    /**
     * Soma por status no periodo. COALESCE evita null quando nao ha
     * lancamentos — o resumo do mes precisa mostrar 0,00 e nao vazio.
     */
    @Query("""
            SELECT COALESCE(SUM(l.valor), 0) FROM Lancamento l
             WHERE l.data BETWEEN :inicio AND :fim
               AND l.status = :status
            """)
    BigDecimal somarPorStatusNoPeriodo(@Param("inicio") LocalDate inicio,
            @Param("fim") LocalDate fim,
            @Param("status") StatusLancamento status);

    @Query("""
            SELECT count(l) FROM Lancamento l
             WHERE l.data BETWEEN :inicio AND :fim
               AND l.status = :status
            """)
    long contarPorStatusNoPeriodo(@Param("inicio") LocalDate inicio,
            @Param("fim") LocalDate fim,
            @Param("status") StatusLancamento status);

    /**
     * Ids dos lancamentos de um pacote em ordem cronologica. A posicao da
     * sessao dentro do pacote ("3/24") e o indice nesta lista — derivar em vez
     * de gravar mantem a numeracao correta mesmo depois de excluir um
     * lancamento do meio.
     */
    @Query("""
            SELECT l.id FROM Lancamento l
             WHERE l.pacote.id = :pacoteId
             ORDER BY l.data, l.createdAt
            """)
    List<UUID> idsOrdenadosDoPacote(@Param("pacoteId") UUID pacoteId);
}
