package com.terapia.api.common.exception;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void cadaRestricaoConhecidaTemMensagemPropria() {
        assertThat(GlobalExceptionHandler.mensagemDaRestricao("ex_agendamentos_sem_sobreposicao"))
                .contains("Conflito de horário");
        assertThat(GlobalExceptionHandler.mensagemDaRestricao("uq_agendamentos_horario_ocupado"))
                .contains("Conflito de horário");
        assertThat(GlobalExceptionHandler.mensagemDaRestricao("uq_lancamentos_agendamento"))
                .contains("já tem um lançamento");
        assertThat(GlobalExceptionHandler.mensagemDaRestricao("uq_pacotes_cliente_ativo"))
                .contains("pacote ativo");
        assertThat(GlobalExceptionHandler.mensagemDaRestricao("uq_prontuarios_agendamento"))
                .contains("já possui um prontuário");
    }

    @Test
    void restricaoDesconhecidaOuAusenteCaiNaMensagemGenerica() {
        String generica = GlobalExceptionHandler.mensagemDaRestricao(null);
        assertThat(generica).contains("conflita com um dado já existente");
        assertThat(GlobalExceptionHandler.mensagemDaRestricao("uq_qualquer_outra")).isEqualTo(generica);
    }

    @Test
    void deadlockOuFalhaDeLockViraConflitoEnaoErroDoServidor() {
        ResponseEntity<ErrorResponse> resposta = handler.handleConflitoDeConcorrencia(
                new CannotAcquireLockException("deadlock detected"));

        assertThat(resposta.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(resposta.getBody().message()).contains("Atualize a tela e tente novamente");
        // A mensagem do driver (que cita processos e transacoes) nao vai para o usuario.
        assertThat(resposta.getBody().message()).doesNotContain("deadlock").doesNotContain("Process");
    }
}
