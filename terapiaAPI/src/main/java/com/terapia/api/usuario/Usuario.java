package com.terapia.api.usuario;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.util.UUID;
import org.hibernate.annotations.UuidGenerator;

@Entity
@Table(name = "usuarios")
public class Usuario {

    @Id
    @UuidGenerator
    private UUID id;

    @Column(nullable = false)
    private String nome;

    @Column(nullable = false, unique = true)
    private String email;

    @Column(name = "senha_hash", nullable = false)
    private String senhaHash;

    /**
     * Access tokens emitidos antes deste instante nao valem mais.
     * Preenchido no logout: e o que faz sair do sistema encerrar a sessao
     * de verdade, e nao so revogar o refresh token.
     */
    @Column(name = "tokens_validos_apos")
    private LocalDateTime tokensValidosApos;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    protected Usuario() {
        // JPA
    }

    public Usuario(String nome, String email, String senhaHash) {
        this.nome = nome;
        this.email = email;
        this.senhaHash = senhaHash;
    }

    public UUID getId() {
        return id;
    }

    public String getNome() {
        return nome;
    }

    public String getEmail() {
        return email;
    }

    public String getSenhaHash() {
        return senhaHash;
    }

    public LocalDateTime getTokensValidosApos() {
        return tokensValidosApos;
    }

    /** Invalida todos os access tokens ja emitidos para esta conta. */
    public void invalidarTokensAnteriores() {
        this.tokensValidosApos = LocalDateTime.now();
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
