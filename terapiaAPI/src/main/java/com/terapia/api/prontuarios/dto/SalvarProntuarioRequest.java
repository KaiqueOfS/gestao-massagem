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
        @Size(max = 5000, message = "Queixa do paciente é longa demais.") String queixaPaciente,
        @Size(max = 2000, message = "Terapia realizada é longa demais.") String terapiaRealizada,
        @Size(max = 5000, message = "Técnicas utilizadas: texto longo demais.") String tecnicasUtilizadas,
        @Size(max = 2000, message = "Músculos trabalhados: texto longo demais.") String musculosTrabalhados,
        @Size(max = 2000, message = "Materiais utilizados: texto longo demais.") String materiaisUtilizados,
        @Size(max = 5000, message = "Feedback pré-sessão: texto longo demais.") String feedbackPre,
        @Size(max = 5000, message = "Feedback pós-sessão: texto longo demais.") String feedbackPos,
        @Size(max = 5000, message = "Relato da terapeuta é longo demais.") String relatoTerapeuta,
        @Size(max = 5000, message = "Observações para a próxima sessão são longas demais.")
        String observacoesProximaSessao,
        @Positive(message = "Duração deve ser maior que zero.")
        @Max(value = 480, message = "A duração máxima de uma sessão é de 480 minutos.") Integer duracao
) {}
