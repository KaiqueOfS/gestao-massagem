package com.terapia.api.common;

import com.terapia.api.ia.ClaudeClient;
import java.sql.Connection;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Healthcheck de verdade: consulta a dependencia sem a qual a aplicacao nao
 * serve nenhuma requisicao.
 *
 * Antes este endpoint devolvia a string "UP" fixa. Com o Postgres parado ele
 * continuava respondendo 200/UP — o orquestrador (Railway) manteria trafego
 * numa instancia incapaz de atender qualquer chamada, e o alarme so viria
 * pela terapeuta.
 *
 * Tres estados:
 *   UP        200 — banco responde; a IA, se configurada, sem falha recente
 *   DEGRADED  200 — banco responde, mas a IA configurada esta falhando.
 *                   A aplicacao serve tudo; so a sugestao esta fora.
 *   DOWN      503 — banco nao responde. Nada funciona.
 *
 * O corpo diz apenas o estado de cada parte. Mensagem de excecao, URL do
 * banco, driver e versao ficam de fora: o endpoint e publico.
 */
@RestController
public class HealthController {

    private static final Logger log = LoggerFactory.getLogger(HealthController.class);

    /** Curto de proposito: healthcheck que demora vira timeout do orquestrador. */
    private static final int TIMEOUT_VALIDACAO_SEGUNDOS = 2;

    private final DataSource dataSource;
    private final ClaudeClient claudeClient;

    public HealthController(DataSource dataSource, ClaudeClient claudeClient) {
        this.dataSource = dataSource;
        this.claudeClient = claudeClient;
    }

    @GetMapping("/api/health")
    public ResponseEntity<Map<String, Object>> health() {
        boolean bancoOk = bancoResponde();

        Map<String, Object> corpo = new LinkedHashMap<>();
        corpo.put("status", bancoOk ? (claudeClient.degradado() ? "DEGRADED" : "UP") : "DOWN");
        corpo.put("service", "terapia-api");
        corpo.put("banco", bancoOk ? "UP" : "DOWN");
        corpo.put("ia", estadoIa());
        corpo.put("timestamp", Instant.now().toString());

        return bancoOk
                ? ResponseEntity.ok(corpo)
                : ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(corpo);
    }

    private String estadoIa() {
        if (!claudeClient.configurado()) {
            return "DESLIGADA";
        }
        return claudeClient.degradado() ? "FALHANDO" : "UP";
    }

    /**
     * A verificacao roda fora da thread da requisicao e com prazo proprio.
     *
     * Sem isso o healthcheck ficava preso: com o banco fora, dataSource
     * .getConnection() bloqueia pelo connectionTimeout do pool (30s por
     * padrao) antes de lancar. O orquestrador desistia antes de receber
     * resposta — e um healthcheck que nao responde e tao ruim quanto um que
     * mente.
     */
    private boolean bancoResponde() {
        CompletableFuture<Boolean> checagem = CompletableFuture.supplyAsync(() -> {
            try (Connection conexao = dataSource.getConnection()) {
                return conexao.isValid(TIMEOUT_VALIDACAO_SEGUNDOS);
            } catch (Exception e) {
                log.warn("Healthcheck: banco nao respondeu ({})", e.getClass().getSimpleName());
                return false;
            }
        });

        try {
            return checagem.get(TIMEOUT_VALIDACAO_SEGUNDOS, TimeUnit.SECONDS);
        } catch (TimeoutException e) {
            // Nao conseguiu nem abrir conexao dentro do prazo: para efeito de
            // health, isso e indisponivel.
            checagem.cancel(true);
            log.warn("Healthcheck: banco nao respondeu em {}s.", TIMEOUT_VALIDACAO_SEGUNDOS);
            return false;
        } catch (InterruptedException e) {
            // So aqui faz sentido restaurar a marca: a thread foi de fato
            // interrompida, e quem chamar depois precisa saber disso.
            Thread.currentThread().interrupt();
            checagem.cancel(true);
            return false;
        } catch (ExecutionException e) {
            // A checagem falhou por conta propria. Nao interrompe a thread do
            // Tomcat: marcar a flag aqui deixaria um rastro de interrupcao que
            // nunca aconteceu, e que atrapalharia o proximo uso desta thread.
            log.warn("Healthcheck: falha ao verificar o banco ({}).",
                    e.getCause() == null ? e.getClass().getSimpleName()
                            : e.getCause().getClass().getSimpleName());
            return false;
        }
    }
}
