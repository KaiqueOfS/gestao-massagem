package com.terapia.api.auth;

import com.terapia.api.common.exception.MuitasTentativasException;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Bloqueio temporario apos tentativas de login malsucedidas.
 *
 * O sistema tem uma unica usuaria e roda em uma unica instancia, entao o
 * contador vive em memoria: nao ha necessidade de tabela nem de Redis, e
 * reiniciar a aplicacao limpar os contadores e um efeito aceitavel.
 *
 * A chave e o email tentado combinado com o IP de origem — bloquear apenas
 * por email permitiria que um atacante trancasse a conta da terapeuta de
 * fora (negacao de servico); bloquear apenas por IP nao segura ataques
 * distribuidos. As duas juntas cobrem o caso realista.
 */
@Component
public class LoginRateLimiter {

    private final int maxTentativas;
    private final Duration janela;
    private final Map<String, Tentativas> registros = new ConcurrentHashMap<>();

    public LoginRateLimiter(
            @Value("${app.login.max-tentativas:5}") int maxTentativas,
            @Value("${app.login.bloqueio-minutos:15}") int bloqueioMinutos) {
        this.maxTentativas = maxTentativas;
        this.janela = Duration.ofMinutes(bloqueioMinutos);
    }

    /** Lanca MuitasTentativasException se a chave estiver bloqueada no momento. */
    public void verificar(String email, String ip) {
        Tentativas t = registros.get(chave(email, ip));
        if (t == null) {
            return;
        }
        if (t.expirou(janela)) {
            registros.remove(chave(email, ip));
            return;
        }
        if (t.contador.get() >= maxTentativas) {
            long minutosRestantes = Math.max(1,
                    janela.minus(Duration.between(t.primeiraFalha, Instant.now())).toMinutes() + 1);
            throw new MuitasTentativasException(
                    "Muitas tentativas de login. Tente novamente em " + minutosRestantes + " minuto(s).");
        }
    }

    public void registrarFalha(String email, String ip) {
        registros.compute(chave(email, ip), (k, atual) -> {
            if (atual == null || atual.expirou(janela)) {
                return new Tentativas();
            }
            atual.contador.incrementAndGet();
            return atual;
        });
        limparExpirados();
    }

    public void registrarSucesso(String email, String ip) {
        registros.remove(chave(email, ip));
    }

    private String chave(String email, String ip) {
        return (email == null ? "" : email.toLowerCase()) + "|" + (ip == null ? "" : ip);
    }

    /** Evita que o mapa cresca indefinidamente com chaves de tentativas antigas. */
    private void limparExpirados() {
        registros.entrySet().removeIf(e -> e.getValue().expirou(janela));
    }

    private static final class Tentativas {
        private final Instant primeiraFalha = Instant.now();
        private final AtomicInteger contador = new AtomicInteger(1);

        private boolean expirou(Duration janela) {
            return Duration.between(primeiraFalha, Instant.now()).compareTo(janela) > 0;
        }
    }
}
