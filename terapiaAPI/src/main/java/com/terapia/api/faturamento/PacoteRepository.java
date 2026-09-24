package com.terapia.api.faturamento;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PacoteRepository extends JpaRepository<Pacote, UUID> {

    @Query("SELECT p FROM Pacote p JOIN FETCH p.cliente WHERE p.id = :id")
    Optional<Pacote> findByIdComCliente(@Param("id") UUID id);

    @Query("""
            SELECT p FROM Pacote p JOIN FETCH p.cliente c
             WHERE (cast(:ativo as Boolean) IS NULL OR p.ativo = :ativo)
             ORDER BY p.createdAt DESC
            """)
    List<Pacote> buscar(@Param("ativo") Boolean ativo);

    @Query("""
            SELECT p FROM Pacote p JOIN FETCH p.cliente c
             WHERE c.id = :clienteId
             ORDER BY p.createdAt DESC
            """)
    List<Pacote> findDoCliente(@Param("clienteId") UUID clienteId);

    /**
     * Pacote ativo do cliente com lock de escrita: dois lancamentos
     * simultaneos para o mesmo cliente serializam aqui, e nao disputam o
     * contador de sessoes.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Pacote p WHERE p.cliente.id = :clienteId AND p.ativo = true")
    Optional<Pacote> findAtivoDoClienteParaAtualizar(@Param("clienteId") UUID clienteId);

    boolean existsByClienteIdAndAtivoTrue(UUID clienteId);

    /** Qualquer pacote, ativo ou encerrado: ambos sao historico financeiro. */
    boolean existsByClienteId(UUID clienteId);

    long countByAtivoTrue();

    @Query("SELECT count(p) > 0 FROM Pacote p WHERE p.cliente.id = :clienteId AND p.ativo = true AND p.id <> :ignorarId")
    boolean existeOutroAtivoDoCliente(@Param("clienteId") UUID clienteId, @Param("ignorarId") UUID ignorarId);
}
