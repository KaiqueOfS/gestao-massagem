package com.terapia.api.auth;

import com.terapia.api.common.exception.MuitasTentativasException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Bloqueio temporario de login por excesso de tentativas.
 *
 * O sistema tem uma unica usuaria e roda em uma unica instancia, entao os
 * contadores vivem em memoria: nao ha necessidade de tabela nem de Redis, e
 * reiniciar a aplicacao limpar os contadores e um efeito aceitavel.
 *
 * Dois tetos, contados na mesma janela:
 *
 * - Por e-mail + IP (padrao 5). O bloqueio fino: quem erra a senha muitas
 *   vezes a partir de um lugar espera, sem trancar a terapeuta que entra de
 *   outro lugar.
 *
 * - Por e-mail, de qualquer origem (padrao 20). O teto que nao depende de IP.
 *   IP e sinal fraco — pode vir de rede distribuida, ou de um proxy
 *   configurado errado — e sem este teto quem trocasse de origem teria
 *   tentativas ilimitadas contra a unica conta do sistema, que guarda dado de
 *   saude. O custo e conhecido: estourado este teto, a propria terapeuta fica
 *   sem entrar ate a janela passar. Para um sistema de uma pessoa, com
 *   prontuario, sigilo pesa mais que 15 minutos de espera.
 *
 * Cada tentativa e RESERVADA antes de a senha ser conferida, numa operacao
 * atomica por chave. Contar so depois da falha deixava uma janela: requisicoes
 * em paralelo passavam todas pela verificacao enquanto o BCrypt ainda rodava,
 * e o teto de 5 virava o numero de requisicoes simultaneas. Login bem-sucedido
 * devolve a reserva — acertar a senha nao conta como tentativa suspeita.
 */
@Component
public class LoginRateLimiter {

    private static final Logger log = LoggerFactory.getLogger(LoginRateLimiter.class);

    private final int maxPorOrigem;
    private final int maxPorConta;
    private final Duration janela;
    private final Clock relogio;
    private final Map<String, Tentativas> porOrigem = new ConcurrentHashMap<>();
    private final Map<String, Tentativas> porConta = new ConcurrentHashMap<>();

    @Autowired
    public LoginRateLimiter(
            @Value("${app.login.max-tentativas:5}") int maxPorOrigem,
            @Value("${app.login.max-tentativas-por-conta:20}") int maxPorConta,
            @Value("${app.login.bloqueio-minutos:15}") int bloqueioMinutos) {
        this(maxPorOrigem, maxPorConta, bloqueioMinutos, Clock.systemUTC());
    }

    LoginRateLimiter(int maxPorOrigem, int maxPorConta, int bloqueioMinutos, Clock relogio) {
        this.maxPorOrigem = maxPorOrigem;
        this.maxPorConta = maxPorConta;
        this.janela = Duration.ofMinutes(bloqueioMinutos);
        this.relogio = relogio;
    }

    /**
     * Reserva uma tentativa de login. Lanca MuitasTentativasException, sem
     * consumir nada, se o e-mail ou o par e-mail+IP ja estiver no teto.
     */
    public void registrarTentativa(String email, String ip) {
        String conta = conta(email);
        Instant agora = relogio.instant();
        limparExpirados(agora);

        reservar(porConta, conta, maxPorConta, agora, ip);
        try {
            reservar(porOrigem, origem(conta, ip), maxPorOrigem, agora, ip);
        } catch (MuitasTentativasException e) {
            // Recusada pela origem: a tentativa nao aconteceu, entao tambem
            // nao pode pesar no teto da conta.
            liberar(porConta, conta);
            throw e;
        }
    }

    /**
     * A tentativa nao chegou a conferir a senha (banco fora do ar, por
     * exemplo): devolve as duas reservas. Falha de infraestrutura nao pode
     * bloquear a terapeuta como se ela tivesse errado a senha.
     */
    public void desfazerTentativa(String email, String ip) {
        String conta = conta(email);
        liberar(porOrigem, origem(conta, ip));
        liberar(porConta, conta);
    }

    /** Login correto: zera a origem e devolve a reserva feita na conta. */
    public void registrarSucesso(String email, String ip) {
        String conta = conta(email);
        porOrigem.remove(origem(conta, ip));
        liberar(porConta, conta);
    }

    /** Apenas para testes: os contadores sobrevivem entre casos do mesmo contexto. */
    void limparTudo() {
        porOrigem.clear();
        porConta.clear();
    }

    private void reservar(Map<String, Tentativas> mapa, String chave, int limite, Instant agora, String ip) {
        mapa.compute(chave, (k, atual) -> {
            if (atual == null || atual.expirou(janela, agora)) {
                return new Tentativas(agora);
            }
            if (atual.quantidade >= limite) {
                // O e-mail nao vai para o log: IP basta para diagnosticar (e
                // para conferir, apos o deploy, que o proxy entrega o IP real).
                log.warn("Login bloqueado temporariamente por excesso de tentativas (origem {}).", ip);
                throw new MuitasTentativasException(
                        "Muitas tentativas de login. Tente novamente em "
                        + minutosRestantes(atual, agora) + " minuto(s).");
            }
            atual.quantidade++;
            return atual;
        });
    }

    private void liberar(Map<String, Tentativas> mapa, String chave) {
        mapa.computeIfPresent(chave, (k, atual) -> --atual.quantidade <= 0 ? null : atual);
    }

    private long minutosRestantes(Tentativas t, Instant agora) {
        long segundos = janela.minus(Duration.between(t.inicio, agora)).toSeconds();
        return Math.max(1, (segundos + 59) / 60);
    }

    private void limparExpirados(Instant agora) {
        porOrigem.entrySet().removeIf(e -> e.getValue().expirou(janela, agora));
        porConta.entrySet().removeIf(e -> e.getValue().expirou(janela, agora));
    }

    private static String conta(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    private static String origem(String conta, String ip) {
        return conta + "|" + (ip == null ? "" : ip);
    }

    /** Mutada apenas dentro de compute/computeIfPresent, que sao atomicos por chave. */
    private static final class Tentativas {
        private final Instant inicio;
        private int quantidade = 1;

        private Tentativas(Instant inicio) {
            this.inicio = inicio;
        }

        private boolean expirou(Duration janela, Instant agora) {
            return Duration.between(inicio, agora).compareTo(janela) > 0;
        }
    }
}
