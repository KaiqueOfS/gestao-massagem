package com.terapia.api.planos;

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
import java.time.LocalDateTime;
import java.util.UUID;
import org.hibernate.annotations.UuidGenerator;

/**
 * Plano de tratamento de um cliente. Cada revisao e um novo registro: o
 * historico mostra como a conduta evoluiu, e o plano vigente e simplesmente
 * o mais recente.
 */
@Entity
@Table(name = "planos_terapeuticos")
public class PlanoTerapeutico {

    @Id
    @UuidGenerator
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "cliente_id", nullable = false)
    private Cliente cliente;

    @Column(name = "queixa_principal", nullable = false, columnDefinition = "text")
    private String queixaPrincipal;

    @Column(name = "nivel_dor", nullable = false)
    private Integer nivelDor;

    @Column(name = "frequencia_recomendada")
    private String frequenciaRecomendada;

    @Column(name = "terapia_indicada")
    private String terapiaIndicada;

    @Column(columnDefinition = "text")
    private String metas;

    @Column(name = "plano_texto", columnDefinition = "text")
    private String planoTexto;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OrigemPlano origem = OrigemPlano.MANUAL;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    protected PlanoTerapeutico() {}

    public PlanoTerapeutico(Cliente cliente) {
        this.cliente = cliente;
    }

    public void preencher(String queixaPrincipal, Integer nivelDor, String frequenciaRecomendada,
            String terapiaIndicada, String metas, String planoTexto, OrigemPlano origem) {
        this.queixaPrincipal = queixaPrincipal;
        this.nivelDor = nivelDor;
        this.frequenciaRecomendada = frequenciaRecomendada;
        this.terapiaIndicada = terapiaIndicada;
        this.metas = metas;
        this.planoTexto = planoTexto;
        this.origem = origem != null ? origem : OrigemPlano.MANUAL;
    }

    public UUID getId() { return id; }
    public Cliente getCliente() { return cliente; }
    public String getQueixaPrincipal() { return queixaPrincipal; }
    public Integer getNivelDor() { return nivelDor; }
    public String getFrequenciaRecomendada() { return frequenciaRecomendada; }
    public String getTerapiaIndicada() { return terapiaIndicada; }
    public String getMetas() { return metas; }
    public String getPlanoTexto() { return planoTexto; }
    public OrigemPlano getOrigem() { return origem; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
