package com.terapia.api.prontuarios;

import com.terapia.api.agendamentos.Agendamento;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.util.UUID;
import org.hibernate.annotations.UuidGenerator;

/**
 * Ficha clinica de UMA sessao. O vinculo e com o agendamento (nao diretamente
 * com o cliente) porque o prontuario documenta o atendimento que aconteceu:
 * data, hora e cliente vem do agendamento, sem duplicacao.
 */
@Entity
@Table(name = "prontuarios")
public class Prontuario {

    @Id
    @UuidGenerator
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "agendamento_id", nullable = false, unique = true)
    private Agendamento agendamento;

    @Column(name = "queixa_paciente", columnDefinition = "text")
    private String queixaPaciente;

    @Column(name = "terapia_realizada", columnDefinition = "text")
    private String terapiaRealizada;

    @Column(name = "tecnicas_utilizadas", columnDefinition = "text")
    private String tecnicasUtilizadas;

    @Column(name = "musculos_trabalhados", columnDefinition = "text")
    private String musculosTrabalhados;

    @Column(name = "materiais_utilizados", columnDefinition = "text")
    private String materiaisUtilizados;

    @Column(name = "feedback_pre", columnDefinition = "text")
    private String feedbackPre;

    @Column(name = "feedback_pos", columnDefinition = "text")
    private String feedbackPos;

    @Column(name = "relato_terapeuta", columnDefinition = "text")
    private String relatoTerapeuta;

    @Column(name = "observacoes_proxima_sessao", columnDefinition = "text")
    private String observacoesProximaSessao;

    private Integer duracao;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    protected Prontuario() {}

    public Prontuario(Agendamento agendamento) {
        this.agendamento = agendamento;
    }

    public void preencher(String queixaPaciente, String terapiaRealizada, String tecnicasUtilizadas,
            String musculosTrabalhados, String materiaisUtilizados, String feedbackPre,
            String feedbackPos, String relatoTerapeuta, String observacoesProximaSessao,
            Integer duracao) {
        this.queixaPaciente = queixaPaciente;
        this.terapiaRealizada = terapiaRealizada;
        this.tecnicasUtilizadas = tecnicasUtilizadas;
        this.musculosTrabalhados = musculosTrabalhados;
        this.materiaisUtilizados = materiaisUtilizados;
        this.feedbackPre = feedbackPre;
        this.feedbackPos = feedbackPos;
        this.relatoTerapeuta = relatoTerapeuta;
        this.observacoesProximaSessao = observacoesProximaSessao;
        this.duracao = duracao;
    }

    public UUID getId() { return id; }
    public Agendamento getAgendamento() { return agendamento; }
    public String getQueixaPaciente() { return queixaPaciente; }
    public String getTerapiaRealizada() { return terapiaRealizada; }
    public String getTecnicasUtilizadas() { return tecnicasUtilizadas; }
    public String getMusculosTrabalhados() { return musculosTrabalhados; }
    public String getMateriaisUtilizados() { return materiaisUtilizados; }
    public String getFeedbackPre() { return feedbackPre; }
    public String getFeedbackPos() { return feedbackPos; }
    public String getRelatoTerapeuta() { return relatoTerapeuta; }
    public String getObservacoesProximaSessao() { return observacoesProximaSessao; }
    public Integer getDuracao() { return duracao; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
