package com.terapia.api.clientes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;
import org.hibernate.annotations.UuidGenerator;

@Entity
@Table(name = "clientes")
public class Cliente {

    @Id
    @UuidGenerator
    private UUID id;

    @Column(nullable = false)
    private String nome;

    @Column(name = "data_nascimento")
    private LocalDate dataNascimento;

    private String telefone;

    private String email;

    @Enumerated(EnumType.STRING)
    private Sexo sexo;

    private String profissao;

    @Column(name = "queixa_principal")
    private String queixaPrincipal;

    @Column(name = "condicoes_saude")
    private String condicoesSaude;

    private String medicamentos;

    private String observacoes;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_atendimento", nullable = false)
    private TipoAtendimento tipoAtendimento = TipoAtendimento.AVULSO;

    /**
     * Clientes com historico nao sao excluidos fisicamente: sao inativados.
     * Preserva agendamentos, prontuarios e lancamentos ja registrados.
     */
    @Column(nullable = false)
    private boolean ativo = true;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    /**
     * Versao para controle otimista. Quem edita informa de qual versao partiu;
     * se o registro ja avancou, a gravacao e recusada em vez de sobrescrever
     * em silencio o que outra edicao gravou.
     */
    @Version
    @Column(nullable = false)
    private Long versao;

    protected Cliente() {}

    public Cliente(String nome, LocalDate dataNascimento, String telefone, String email,
                   Sexo sexo, String profissao, String queixaPrincipal, String condicoesSaude,
                   String medicamentos, String observacoes, TipoAtendimento tipoAtendimento) {
        this.nome = nome;
        this.dataNascimento = dataNascimento;
        this.telefone = telefone;
        this.email = email;
        this.sexo = sexo;
        this.profissao = profissao;
        this.queixaPrincipal = queixaPrincipal;
        this.condicoesSaude = condicoesSaude;
        this.medicamentos = medicamentos;
        this.observacoes = observacoes;
        this.tipoAtendimento = tipoAtendimento != null ? tipoAtendimento : TipoAtendimento.AVULSO;
    }

    public void atualizar(String nome, LocalDate dataNascimento, String telefone, String email,
                          Sexo sexo, String profissao, String queixaPrincipal, String condicoesSaude,
                          String medicamentos, String observacoes, TipoAtendimento tipoAtendimento) {
        this.nome = nome;
        this.dataNascimento = dataNascimento;
        this.telefone = telefone;
        this.email = email;
        this.sexo = sexo;
        this.profissao = profissao;
        this.queixaPrincipal = queixaPrincipal;
        this.condicoesSaude = condicoesSaude;
        this.medicamentos = medicamentos;
        this.observacoes = observacoes;
        this.tipoAtendimento = tipoAtendimento;
    }

    public void inativar() {
        this.ativo = false;
    }

    public void reativar() {
        this.ativo = true;
    }

    public UUID getId() { return id; }
    public String getNome() { return nome; }
    public LocalDate getDataNascimento() { return dataNascimento; }
    public String getTelefone() { return telefone; }
    public String getEmail() { return email; }
    public Sexo getSexo() { return sexo; }
    public String getProfissao() { return profissao; }
    public String getQueixaPrincipal() { return queixaPrincipal; }
    public String getCondicoesSaude() { return condicoesSaude; }
    public String getMedicamentos() { return medicamentos; }
    public String getObservacoes() { return observacoes; }
    public TipoAtendimento getTipoAtendimento() { return tipoAtendimento; }
    public boolean isAtivo() { return ativo; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public Long getVersao() { return versao; }
}
