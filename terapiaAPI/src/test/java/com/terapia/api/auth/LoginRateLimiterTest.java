package com.terapia.api.auth;

import com.terapia.api.common.exception.MuitasTentativasException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Regras do limitador sem Spring nem banco: tempo controlado por um relogio
 * de teste e concorrencia de verdade, com varias threads.
 */
class LoginRateLimiterTest {

    private static final String EMAIL = "terapeuta@teste.com";

    /** Relogio que so anda quando o teste manda. */
    private static final class RelogioDeTeste extends Clock {
        private Instant agora = Instant.parse("2026-09-24T12:00:00Z");

        void avancar(Duration duracao) {
            agora = agora.plus(duracao);
        }

        @Override public ZoneId getZone() { return ZoneId.of("UTC"); }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return agora; }
    }

    private final RelogioDeTeste relogio = new RelogioDeTeste();
    private final LoginRateLimiter limitador = new LoginRateLimiter(3, 6, 15, relogio);

    private void falhar(String email, String ip) {
        limitador.registrarTentativa(email, ip);
    }

    @Test
    void mesmaOrigemEhBloqueadaNoTeto() {
        for (int i = 0; i < 3; i++) {
            falhar(EMAIL, "203.0.113.1");
        }
        assertThatThrownBy(() -> falhar(EMAIL, "203.0.113.1"))
                .isInstanceOf(MuitasTentativasException.class)
                .hasMessageContaining("15 minuto(s)");
    }

    @Test
    void trocarDeOrigemEsbarraNoTetoDaConta() {
        for (int i = 0; i < 6; i++) {
            falhar(EMAIL, "198.51.100." + i);
        }
        assertThatThrownBy(() -> falhar(EMAIL, "198.51.100.99"))
                .isInstanceOf(MuitasTentativasException.class);
    }

    @Test
    void contaEhComparadaSemDiferenciarMaiusculas() {
        for (int i = 0; i < 3; i++) {
            falhar(i % 2 == 0 ? EMAIL : " Terapeuta@Teste.COM ", "203.0.113.1");
        }
        assertThatThrownBy(() -> falhar(EMAIL.toUpperCase(), "203.0.113.1"))
                .isInstanceOf(MuitasTentativasException.class);
    }

    @Test
    void outraContaNaMesmaOrigemNaoEhAfetada() {
        for (int i = 0; i < 3; i++) {
            falhar(EMAIL, "203.0.113.1");
        }
        assertThatCode(() -> falhar("outra@teste.com", "203.0.113.1")).doesNotThrowAnyException();
    }

    @Test
    void depoisDaJanelaAsTentativasVoltamASerAceitas() {
        for (int i = 0; i < 6; i++) {
            falhar(EMAIL, "198.51.100." + (i % 2));
        }
        assertThatThrownBy(() -> falhar(EMAIL, "198.51.100.1"))
                .isInstanceOf(MuitasTentativasException.class);

        relogio.avancar(Duration.ofMinutes(14));
        assertThatThrownBy(() -> falhar(EMAIL, "198.51.100.1"))
                .isInstanceOf(MuitasTentativasException.class)
                .hasMessageContaining("1 minuto(s)");

        relogio.avancar(Duration.ofMinutes(2));
        assertThatCode(() -> falhar(EMAIL, "198.51.100.1")).doesNotThrowAnyException();
    }

    @Test
    void sucessoZeraAOrigemENaoContaComoTentativa() {
        falhar(EMAIL, "203.0.113.1");
        falhar(EMAIL, "203.0.113.1");
        limitador.registrarTentativa(EMAIL, "203.0.113.1");
        limitador.registrarSucesso(EMAIL, "203.0.113.1");

        // Origem zerada: cabem 3 falhas de novo. Conta: 2 falhas + 3 = 5 < 6.
        for (int i = 0; i < 3; i++) {
            falhar(EMAIL, "203.0.113.1");
        }
        assertThatCode(() -> falhar(EMAIL, "203.0.113.2")).doesNotThrowAnyException();
        assertThatThrownBy(() -> falhar(EMAIL, "203.0.113.3"))
                .isInstanceOf(MuitasTentativasException.class);
    }

    @Test
    void tentativaDesfeitaNaoConta() {
        for (int i = 0; i < 10; i++) {
            limitador.registrarTentativa(EMAIL, "203.0.113.1");
            limitador.desfazerTentativa(EMAIL, "203.0.113.1");
        }
        assertThatCode(() -> falhar(EMAIL, "203.0.113.1")).doesNotThrowAnyException();
    }

    @Test
    void tentativaRecusadaPelaOrigemNaoPesaNaConta() {
        for (int i = 0; i < 3; i++) {
            falhar(EMAIL, "203.0.113.1");
        }
        for (int i = 0; i < 10; i++) {
            assertThatThrownBy(() -> falhar(EMAIL, "203.0.113.1"))
                    .isInstanceOf(MuitasTentativasException.class);
        }
        // Conta com 3 tentativas reais: outra origem ainda tem espaco.
        assertThatCode(() -> falhar(EMAIL, "203.0.113.2")).doesNotThrowAnyException();
    }

    /**
     * O caso da corrida: antes, a checagem e o registro da falha eram passos
     * separados e o BCrypt rodava entre eles. Requisicoes simultaneas passavam
     * todas pela checagem, e o teto virava o numero de requisicoes em voo.
     */
    @Test
    void tentativasSimultaneasNaoPassamDoTeto() throws Exception {
        int threads = 50;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch largada = new CountDownLatch(1);
        AtomicInteger aceitas = new AtomicInteger();
        List<Future<?>> tarefas = new ArrayList<>();
        try {
            for (int i = 0; i < threads; i++) {
                tarefas.add(executor.submit(() -> {
                    largada.await();
                    try {
                        limitador.registrarTentativa(EMAIL, "203.0.113.1");
                        aceitas.incrementAndGet();
                    } catch (MuitasTentativasException esperado) {
                        // recusada
                    }
                    return null;
                }));
            }
            largada.countDown();
            for (Future<?> tarefa : tarefas) {
                tarefa.get(10, TimeUnit.SECONDS);
            }
        } finally {
            executor.shutdownNow();
        }

        assertThat(aceitas.get()).isEqualTo(3);
    }
}
