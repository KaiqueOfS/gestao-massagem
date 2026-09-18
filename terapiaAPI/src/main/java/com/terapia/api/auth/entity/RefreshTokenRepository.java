package com.terapia.api.auth.entity;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, UUID> {

    Optional<RefreshToken> findByTokenHash(String tokenHash);

    /** Revoga todos os refresh tokens ativos de um usuario (usado no logout). */
    @Modifying
    @Query("UPDATE RefreshToken rt SET rt.revogadoEm = CURRENT_TIMESTAMP "
            + "WHERE rt.usuario.id = :usuarioId AND rt.revogadoEm IS NULL")
    void revogarTodosDoUsuario(UUID usuarioId);
}
