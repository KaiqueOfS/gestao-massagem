package com.terapia.api.prontuarios.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Todos os campos clinicos sao opcionais: a terapeuta registra o que faz
 * sentido para aquela sessao. O limite de tamanho existe para conter abuso
 * de payload, nao para restringir o registro clinico.
 */
public record SalvarProntuarioRequest(
        @Size(max = 5000, message = "Queixa do paciente e longa demais.") String queixaPaciente,
        @Size(max = 2000, message = "Terapia realizada e longa demais.") String terapiaRealizada,
        @Size(max = 5000, message = "Tecnicas utilizadas e longo demais.") String tecnicasUtilizadas,
        @Size(max = 2000, message = "Musculos trabalhados e longo demais.") String musculosTrabalhados,
        @Size(max = 2000, message = "Materiais utilizados e longo demais.") String materiaisUtilizados,
        @Size(max = 5000, message = "Feedback pre-sessao e longo demais.") String feedbackPre,
        @Size(max = 5000, message = "Feedback pos-sessao e longo demais.") String feedbackPos,
        @Size(max = 5000, message = "Relato da terapeuta e longo demais.") String relatoTerapeuta,
        @Size(max = 5000, message = "Observacoes para a proxima sessao sao longas demais.")
        String observacoesProximaSessao,
        @Positive(message = "Duracao deve ser maior que zero.")
        @Max(value = 480, message = "Duracao maxima de uma sessao e 480 minutos.") Integer duracao
) {}
