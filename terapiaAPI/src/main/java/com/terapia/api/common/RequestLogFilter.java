package com.terapia.api.common;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Observabilidade proporcional ao tamanho do produto: um identificador por
 * requisicao e UMA linha de log ao final dela.
 *
 * Responde a pergunta "a usuaria disse que ficou lento as 14h, o que
 * aconteceu?": a linha traz metodo, caminho, status e duracao, e o mesmo
 * identificador aparece no cabecalho X-Request-Id, no corpo de todo erro
 * (campo requestId) e em qualquer outra linha de log da mesma requisicao
 * (padrao de log em application.yml).
 *
 * O que NUNCA entra no log: query string (a busca de clientes manda nome de
 * pessoa em ?nome=), cabecalhos (Authorization), corpo da requisicao ou da
 * resposta (dado clinico) e o e-mail de quem esta logado.
 *
 * Roda antes do Spring Security (ordem mais alta) para que o identificador
 * tambem cubra 401 e 403 e as linhas dos proprios filtros de autenticacao.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestLogFilter extends OncePerRequestFilter {

    public static final String CHAVE_MDC = "rid";
    public static final String CABECALHO = "X-Request-Id";

    /** Cabecalho que o proxy do Render injeta; aproveitar permite cruzar com o painel dele. */
    private static final String CABECALHO_RENDER = "rndr-id";

    /** Acima disto a requisicao e logada como lenta (WARN), mesmo com status 200. */
    static final long LIMIAR_LENTA_MS = 1000;

    /** Valor vindo de fora so e aceito se for inofensivo: sem espaco nem quebra de linha. */
    private static final Pattern ID_ACEITO = Pattern.compile("^[A-Za-z0-9._-]{8,64}$");

    private static final Logger log = LoggerFactory.getLogger("com.terapia.api.http");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
            FilterChain chain) throws ServletException, IOException {
        long inicio = System.nanoTime();
        String id = identificador(request);
        MDC.put(CHAVE_MDC, id);
        response.setHeader(CABECALHO, id);
        try {
            chain.doFilter(request, response);
        } finally {
            registrar(request, response.getStatus(), (System.nanoTime() - inicio) / 1_000_000);
            MDC.remove(CHAVE_MDC);
        }
    }

    /** Caminho legitimo cabe em muito menos; o resto seria um cliente hostil enchendo o log. */
    static final int MAX_CAMINHO_NO_LOG = 200;

    private void registrar(HttpServletRequest request, int status, long ms) {
        String bruto = request.getRequestURI();
        String caminho = bruto.length() > MAX_CAMINHO_NO_LOG
                ? bruto.substring(0, MAX_CAMINHO_NO_LOG) + "…(+" + (bruto.length() - MAX_CAMINHO_NO_LOG) + ")"
                : bruto;

        // O keep-alive chama /api/ping a cada poucos minutos: logar cada
        // chamada enterraria o que importa. Se ele falhar, aparece.
        if ("/api/ping".equals(bruto) && status < 400) {
            return;
        }

        if (status >= 500) {
            log.warn("{} {} -> {} em {} ms", request.getMethod(), caminho, status, ms);
        } else if (ms >= LIMIAR_LENTA_MS) {
            log.warn("{} {} -> {} em {} ms (lenta)", request.getMethod(), caminho, status, ms);
        } else {
            log.info("{} {} -> {} em {} ms", request.getMethod(), caminho, status, ms);
        }
    }

    private String identificador(HttpServletRequest request) {
        for (String cabecalho : new String[] {CABECALHO, CABECALHO_RENDER}) {
            String valor = request.getHeader(cabecalho);
            if (valor != null && ID_ACEITO.matcher(valor).matches()) {
                return valor;
            }
        }
        return UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }
}
