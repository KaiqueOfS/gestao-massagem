package com.terapia.api.common;

import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Sinal de vida do processo, e nada alem disso: nao toca no banco nem na IA.
 *
 * Existe por causa do plano gratuito. O Render hiberna o servico sem trafego,
 * entao um keep-alive externo chama a API a cada ~10 minutos. Se esse
 * keep-alive batesse no /api/health — que consulta o banco de proposito —, o
 * Neon nunca chegaria ao scale-to-zero e a cota mensal de computacao acabaria
 * antes do fim do mes. Keep-alive e Health Check Path do Render apontam para
 * ca; o /api/health continua sendo a verificacao de verdade, feita a mao.
 *
 * Sem token, o JwtAuthenticationFilter retorna antes de qualquer consulta,
 * entao a requisicao inteira passa longe do pool de conexoes.
 */
@RestController
public class PingController {

    @GetMapping("/api/ping")
    public Map<String, String> ping() {
        return Map.of("status", "OK");
    }
}
