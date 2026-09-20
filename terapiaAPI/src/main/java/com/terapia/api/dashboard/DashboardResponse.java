package com.terapia.api.dashboard;

import com.terapia.api.agendamentos.dto.AgendamentoResponse;
import java.time.LocalDate;
import java.util.List;

/**
 * Responde as perguntas que a terapeuta faz ao abrir o sistema: o que
 * acontece hoje, o que vem depois e como esta a semana. Nada de numero
 * decorativo — cada campo aqui existe porque leva a uma acao.
 */
public record DashboardResponse(
        LocalDate hoje,
        List<AgendamentoResponse> sessoesDeHoje,
        List<AgendamentoResponse> proximosAtendimentos,
        long clientesAtivos,
        long sessoesConcluidasNaSemana,
        long sessoesAgendadasNaSemana,
        /** Sessoes concluidas que ainda nao tem prontuario registrado. */
        long prontuariosPendentes,
        /** As primeiras dessas sessoes, para o dashboard levar direto ao registro. */
        List<AgendamentoResponse> sessoesSemProntuario
) {}
