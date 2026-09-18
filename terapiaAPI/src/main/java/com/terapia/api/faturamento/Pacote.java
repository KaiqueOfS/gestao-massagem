package com.terapia.api.faturamento;

import com.terapia.api.clientes.Cliente;
import com.terapia.api.common.exception.RegraDeNegocioException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;
import org.hibernate.annotations.UuidGenerator;

/**
 * Pacote de sessoes contratado por um cliente.
 *
 * O contador de sessoes vive aqui (e nao e recalculado por COUNT de
 * lancamentos) para que o CHECK do banco — sessoes_realizadas entre 0 e
 * total_sessoes — seja a garantia final contra consumo alem do contratado.
 */
@Entity
@Table(name = "pacotes")
public class Pacote {

    @Id
    @UuidGenerator
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "cliente_id", nullable = false)
    private Cliente cliente;

    @Column(name = "total_sessoes", nullable = false)
    private Integer totalSessoes;

    @Column(name = "sessoes_realizadas", nullable = false)
    private Integer sessoesRealizadas = 0;

    @Column(name = "valor_total", nullable = false)
    private BigDecimal valorTotal;

    private String descricao;

    @Column(nullable = false)
    private boolean ativo = true;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    protected Pacote() {}

    public Pacote(Cliente cliente, Integer totalSessoes, BigDecimal valorTotal, String descricao) {
        this.cliente = cliente;
        this.totalSessoes = totalSessoes;
        this.valorTotal = valorTotal;
        this.descricao = descricao;
    }

    /** Consome uma sessao. O pacote se encerra sozinho ao atingir o total. */
    public void consumirSessao() {
        if (!ativo) {
            throw new RegraDeNegocioException("Este pacote ja foi encerrado.");
        }
        if (sessoesRealizadas >= totalSessoes) {
            throw new RegraDeNegocioException(
                    "O pacote ja teve todas as " + totalSessoes + " sessoes utilizadas.");
        }
        sessoesRealizadas++;
        if (sessoesRealizadas.equals(totalSessoes)) {
            ativo = false;
        }
    }

    /**
     * Devolve uma sessao ao pacote quando o lancamento correspondente e
     * excluido. Um pacote encerrado por completude volta a ficar ativo — mas
     * so se ninguem tiver criado outro pacote para o cliente nesse meio tempo
     * (a decisao fica com o service, que consulta o indice unico).
     */
    public void devolverSessao(boolean podeReativar) {
        if (sessoesRealizadas > 0) {
            sessoesRealizadas--;
        }
        if (podeReativar && sessoesRealizadas < totalSessoes) {
            ativo = true;
        }
    }

    public void encerrar() {
        this.ativo = false;
    }

    public void atualizar(Integer totalSessoes, BigDecimal valorTotal, String descricao) {
        if (totalSessoes < sessoesRealizadas) {
            throw new RegraDeNegocioException(
                    "O pacote ja tem " + sessoesRealizadas + " sessoes utilizadas; "
                    + "o total nao pode ser menor que isso.");
        }
        this.totalSessoes = totalSessoes;
        this.valorTotal = valorTotal;
        this.descricao = descricao;
    }

    public UUID getId() { return id; }
    public Cliente getCliente() { return cliente; }
    public Integer getTotalSessoes() { return totalSessoes; }
    public Integer getSessoesRealizadas() { return sessoesRealizadas; }
    public BigDecimal getValorTotal() { return valorTotal; }
    public String getDescricao() { return descricao; }
    public boolean isAtivo() { return ativo; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
