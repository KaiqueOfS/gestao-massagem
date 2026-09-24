package com.terapia.api.auth;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Descobre o IP de origem de uma requisicao sem confiar no que o proprio
 * cliente escreveu.
 *
 * O X-Forwarded-For e uma lista que cada proxy ESTENDE: ele acrescenta ao fim
 * o endereco de quem se conectou a ele e repassa o resto como recebeu. O
 * cliente pode mandar o header ja preenchido com o que quiser — o Render nao
 * limpa, so acrescenta. Por isso o primeiro elemento (o que o codigo usava
 * antes) e justamente o unico que o atacante controla: trocar o valor a cada
 * tentativa zerava o bloqueio de login.
 *
 * O confiavel e contar a partir do fim. Com N proxies confiaveis a frente da
 * aplicacao, as N ultimas entradas foram escritas por eles, e a de posicao
 * N (a partir da direita) e o endereco que o proxy mais externo viu se
 * conectar — o cliente. Tudo a esquerda disso e texto do cliente e e
 * ignorado.
 *
 * N vem de app.login.proxies-confiaveis:
 *   0 (padrao) — sem proxy: vale o endereco da conexao TCP e o header e
 *                ignorado por completo. E o caso do desenvolvimento local.
 *   1          — um proxy (producao no Render, ver application-prod.yml).
 *
 * Header ausente, ou com menos entradas do que proxies declarados, significa
 * que a requisicao nao passou pelo caminho esperado: vale o endereco da
 * conexao, nunca um valor parcial do header.
 */
@Component
public class IpDoCliente {

    private final int proxiesConfiaveis;

    public IpDoCliente(@Value("${app.login.proxies-confiaveis:0}") int proxiesConfiaveis) {
        if (proxiesConfiaveis < 0) {
            throw new IllegalArgumentException("app.login.proxies-confiaveis nao pode ser negativo.");
        }
        this.proxiesConfiaveis = proxiesConfiaveis;
    }

    public String de(HttpServletRequest request) {
        if (proxiesConfiaveis == 0) {
            return request.getRemoteAddr();
        }
        String encaminhado = request.getHeader("X-Forwarded-For");
        if (encaminhado == null || encaminhado.isBlank()) {
            return request.getRemoteAddr();
        }
        String[] saltos = encaminhado.split(",");
        int posicaoDoCliente = saltos.length - proxiesConfiaveis;
        if (posicaoDoCliente < 0) {
            return request.getRemoteAddr();
        }
        String ip = saltos[posicaoDoCliente].trim();
        return ip.isEmpty() ? request.getRemoteAddr() : ip;
    }
}
