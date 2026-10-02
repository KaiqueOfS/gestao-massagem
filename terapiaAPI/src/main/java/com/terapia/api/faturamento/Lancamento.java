package com.terapia.api.faturamento;

import com.terapia.api.agendamentos.Agendamento;
import com.terapia.api.clientes.Cliente;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;
import org.hibernate.annotations.UuidGenerator;

/**
 * Registro financeiro de UMA sessao. O indice unico em agendamento_id e o que
 * impede a mesma sessao de ser cobrada duas vezes, inclusive sob requisicoes
 * simultaneas.
 *
 * 'data' e a data da sessao (competencia), nao a data de insercao: um
 * lancamento registrado com atraso continua pertencendo ao mes do atendimento.
 */
@Entity
@Table(name = "lancamentos")
public class Lancamento {

    @Id
    @UuidGenerator
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "agendamento_id", nullable = false, unique = true)
    private Agendamento agendamento;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "cliente_id", nullable = false)
    private Cliente cliente;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "pacote_id")
    private Pacote pacote;

    @Column(nullable = false)
    private BigDecimal valor;

    @Enumerated(EnumType.STRING)
    @Column(name = "forma_pagamento", nullable = false)
    private FormaPagamento formaPagamento;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private StatusLancamento status = StatusLancamento.PENDENTE;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TipoLancamento tipo;

    @Column(nullable = false)
    private LocalDate data;

    /**
     * Quando foi marcado como pago (trilha informativa; nao entra em nenhum
     * total — ver README, "competencia"). Nulo se pendente ou se foi pago antes
     * de este campo existir.
     */
    @Column(name = "pago_em")
    private LocalDate pagoEm;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    protected Lancamento() {}

    public Lancamento(Agendamento agendamento, Pacote pacote, BigDecimal valor,
            FormaPagamento formaPagamento, StatusLancamento status, TipoLancamento tipo) {
        this.agendamento = agendamento;
        // O cliente vem do agendamento, nunca do corpo da requisicao: assim
        // lancamento e sessao nao podem apontar para clientes diferentes.
        this.cliente = agendamento.getCliente();
        this.pacote = pacote;
        this.valor = valor;
        this.formaPagamento = formaPagamento;
        this.status = status != null ? status : StatusLancamento.PENDENTE;
        this.pagoEm = this.status == StatusLancamento.PAGO ? LocalDate.now() : null;
        this.tipo = tipo;
        this.data = agendamento.getData();
    }

    public void alterarStatus(StatusLancamento novo) {
        if (novo == this.status) {
            return;
        }
        this.status = novo;
        this.pagoEm = novo == StatusLancamento.PAGO ? LocalDate.now() : null;
    }

    public void atualizarCobranca(BigDecimal valor, FormaPagamento formaPagamento) {
        this.valor = valor;
        this.formaPagamento = formaPagamento;
    }

    public UUID getId() { return id; }
    public Agendamento getAgendamento() { return agendamento; }
    public Cliente getCliente() { return cliente; }
    public Pacote getPacote() { return pacote; }
    public BigDecimal getValor() { return valor; }
    public FormaPagamento getFormaPagamento() { return formaPagamento; }
    public StatusLancamento getStatus() { return status; }
    public TipoLancamento getTipo() { return tipo; }
    public LocalDate getData() { return data; }
    public LocalDate getPagoEm() { return pagoEm; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
