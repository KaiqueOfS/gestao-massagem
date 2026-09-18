package com.terapia.api.prontuarios;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProntuarioRepository extends JpaRepository<Prontuario, UUID> {

    @Query("SELECT p FROM Prontuario p JOIN FETCH p.agendamento a JOIN FETCH a.cliente WHERE p.id = :id")
    Optional<Prontuario> findByIdCompleto(@Param("id") UUID id);

    @Query("""
            SELECT p FROM Prontuario p JOIN FETCH p.agendamento a JOIN FETCH a.cliente
             WHERE a.id = :agendamentoId
            """)
    Optional<Prontuario> findByAgendamentoId(@Param("agendamentoId") UUID agendamentoId);

    boolean existsByAgendamentoId(UUID agendamentoId);

    /** Historico clinico do cliente, da sessao mais recente para a mais antiga. */
    @Query("""
            SELECT p FROM Prontuario p JOIN FETCH p.agendamento a JOIN FETCH a.cliente c
             WHERE c.id = :clienteId
             ORDER BY a.data DESC, a.hora DESC
            """)
    List<Prontuario> findHistoricoDoCliente(@Param("clienteId") UUID clienteId);
}
