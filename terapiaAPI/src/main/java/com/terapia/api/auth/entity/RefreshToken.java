package com.terapia.api.auth.entity;

import com.terapia.api.usuario.Usuario;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.util.UUID;
import org.hibernate.annotations.UuidGenerator;

/**
 * Representa um refresh token persistido.
 *
 * Armazenamos apenas o SHA-256 (token_hash) e nunca o valor bruto: se o
 * banco vazar, os hashes nao servem para autenticar sem o segredo que
 * gera o token original.
 *
 * Rotacao: ao usar um refresh token para emitir um novo access token, o token
 * atual e revogado (revogado_em preenchido) e um novo e criado. Um token
 * revogado ou expirado retorna 401 imediatamente.
 */
@Entity
@Table(name = "refresh_tokens")
public class RefreshToken {

    @Id
    @UuidGenerator
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "usuario_id", nullable = false)
    private Usuario usuario;

    @Column(name = "token_hash", nullable = false, unique = true)
    private String tokenHash;

    @Column(name = "expira_em", nullable = false)
    private LocalDateTime expiraEm;

    @Column(name = "revogado_em")
    private LocalDateTime revogadoEm;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    protected RefreshToken() {
        // JPA
    }

    public RefreshToken(Usuario usuario, String tokenHash, LocalDateTime expiraEm) {
        this.usuario = usuario;
        this.tokenHash = tokenHash;
        this.expiraEm = expiraEm;
    }

    public UUID getId() {
        return id;
    }

    public Usuario getUsuario() {
        return usuario;
    }

    public String getTokenHash() {
        return tokenHash;
    }

    public LocalDateTime getExpiraEm() {
        return expiraEm;
    }

    public LocalDateTime getRevogadoEm() {
        return revogadoEm;
    }

    public boolean isRevogado() {
        return revogadoEm != null;
    }

    public boolean isExpirado() {
        return LocalDateTime.now().isAfter(expiraEm);
    }

    public boolean isValido() {
        return !isRevogado() && !isExpirado();
    }

    /** Revoga este token (chamado no logout ou na rotacao). */
    public void revogar() {
        this.revogadoEm = LocalDateTime.now();
    }
}
