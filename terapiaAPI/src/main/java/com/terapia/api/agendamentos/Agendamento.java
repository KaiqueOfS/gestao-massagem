package com.terapia.api.agendamentos;

import com.terapia.api.clientes.Cliente;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.UUID;
import org.hibernate.annotations.UuidGenerator;

@Entity
@Table(name = "agendamentos")
public class Agendamento {

    @Id
    @UuidGenerator
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cliente_id", nullable = false)
    private Cliente cliente;

    @Column(nullable = false)
    private LocalDate data;

    @Column(nullable = false)
    private LocalTime hora;

    @Column(nullable = false)
    private Integer duracao;

    @Column(name = "tipo_terapia", nullable = false)
    private String tipoTerapia;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private StatusAgendamento status = StatusAgendamento.AGENDADO;

    @Column(name = "concluido_em")
    private LocalDateTime concluidoEm;

    @Column(name = "cancelado_em")
    private LocalDateTime canceladoEm;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    protected Agendamento() {}

    public Agendamento(Cliente cliente, LocalDate data, LocalTime hora, Integer duracao,
                       String tipoTerapia, StatusAgendamento status) {
        this.cliente = cliente;
        this.data = data;
        this.hora = hora;
        this.duracao = duracao;
        this.tipoTerapia = tipoTerapia;
        this.status = status != null ? status : StatusAgendamento.AGENDADO;
    }

    public void atualizar(Cliente cliente, LocalDate data, LocalTime hora, Integer duracao, String tipoTerapia) {
        this.cliente = cliente;
        this.data = data;
        this.hora = hora;
        this.duracao = duracao;
        this.tipoTerapia = tipoTerapia;
    }

    public void concluir() {
        this.status = StatusAgendamento.CONCLUIDO;
        this.concluidoEm = LocalDateTime.now();
    }

    public void cancelar() {
        this.status = StatusAgendamento.CANCELADO;
        this.canceladoEm = LocalDateTime.now();
    }

    public UUID getId() { return id; }
    public Cliente getCliente() { return cliente; }
    public LocalDate getData() { return data; }
    public LocalTime getHora() { return hora; }
    public Integer getDuracao() { return duracao; }
    public String getTipoTerapia() { return tipoTerapia; }
    public StatusAgendamento getStatus() { return status; }
    public LocalDateTime getConcluidoEm() { return concluidoEm; }
    public LocalDateTime getCanceladoEm() { return canceladoEm; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
