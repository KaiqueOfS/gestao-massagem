package com.terapia.api.auth.entity;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, UUID> {

    Optional<RefreshToken> findByTokenHash(String tokenHash);

    /**
     * Consome o token de forma atomica: marca como revogado SE ainda estiver
     * valido, e devolve quantas linhas mudaram. 1 = esta chamada consumiu o
     * token; 0 = ja estava revogado, expirado, ou outra requisicao concorrente
     * chegou primeiro.
     *
     * E o banco, e nao a aplicacao, que decide o vencedor. Com read-check-write
     * em Java, duas renovacoes simultaneas liam "valido" as duas e o sistema
     * emitia duas sessoes vivas a partir de um unico refresh token.
     */
    @Modifying
    @Query("UPDATE RefreshToken rt SET rt.revogadoEm = :agora "
            + "WHERE rt.tokenHash = :tokenHash "
            + "  AND rt.revogadoEm IS NULL "
            + "  AND rt.expiraEm > :agora")
    int consumir(String tokenHash, LocalDateTime agora);

    /** Revoga todos os refresh tokens ativos de um usuario (usado no logout). */
    @Modifying
    @Query("UPDATE RefreshToken rt SET rt.revogadoEm = CURRENT_TIMESTAMP "
            + "WHERE rt.usuario.id = :usuarioId AND rt.revogadoEm IS NULL")
    void revogarTodosDoUsuario(UUID usuarioId);
}
