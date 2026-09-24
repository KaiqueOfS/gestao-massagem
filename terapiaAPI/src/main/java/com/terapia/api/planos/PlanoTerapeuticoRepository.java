package com.terapia.api.planos;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PlanoTerapeuticoRepository extends JpaRepository<PlanoTerapeutico, UUID> {

    @Query("SELECT p FROM PlanoTerapeutico p JOIN FETCH p.cliente WHERE p.id = :id")
    Optional<PlanoTerapeutico> findByIdComCliente(@Param("id") UUID id);

    @Query("""
            SELECT p FROM PlanoTerapeutico p JOIN FETCH p.cliente c
             WHERE c.id = :clienteId
             ORDER BY p.createdAt DESC
            """)
    List<PlanoTerapeutico> findHistoricoDoCliente(@Param("clienteId") UUID clienteId);

    /** Plano vigente: o mais recente do cliente. */
    @Query("""
            SELECT p FROM PlanoTerapeutico p JOIN FETCH p.cliente c
             WHERE c.id = :clienteId
             ORDER BY p.createdAt DESC
            """)
    List<PlanoTerapeutico> findVigente(@Param("clienteId") UUID clienteId, Pageable pageable);

    boolean existsByClienteId(UUID clienteId);
}
