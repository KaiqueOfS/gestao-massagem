package com.terapia.api.config;

import com.terapia.api.common.exception.ErrorResponse;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.ObjectMapper;

/**
 * Recusa corpo de requisicao acima do teto antes de qualquer processamento.
 *
 * Sem isto o sistema aceitava 50 MB numa chamada NAO autenticada de login:
 * parseava tudo, gastava CPU e memoria, e so entao respondia 401. Bastava
 * repetir em paralelo para consumir a instancia sem nem ter credencial.
 *
 * Os tetos saem do dominio, nao de um numero redondo qualquer:
 *
 *   /api/auth/*  →  8 KB. Login e email + senha; refresh e um UUID. Nada
 *                   legitimo aqui passa de alguns bytes. E a rota publica,
 *                   entao e a que precisa do teto mais apertado.
 *
 *   demais rotas → 128 KB. O maior corpo legitimo e o cadastro completo de
 *                   cliente ou um prontuario: os campos de texto somam pouco
 *                   mais de 10 KB no pior caso (ver @Size nos DTOs). 128 KB da
 *                   uma ordem de grandeza de folga e ainda esta muito abaixo
 *                   do que custaria caro processar.
 *
 * Roda antes do filtro de autenticacao: recusar cedo e o ponto.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class LimiteDeTamanhoFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(LimiteDeTamanhoFilter.class);

    static final int LIMITE_AUTH_BYTES = 8 * 1024;
    static final int LIMITE_PADRAO_BYTES = 128 * 1024;

    private final ObjectMapper objectMapper;

    public LimiteDeTamanhoFilter(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {

        int limite = limiteDe(request.getRequestURI());
        long tamanho = request.getContentLengthLong();

        // -1 = sem Content-Length (transfer-encoding: chunked). O Tomcat ja
        // limita o que engole nesse modo; aqui so tratamos o caso declarado,
        // que e o de todo cliente HTTP comum.
        if (tamanho > limite) {
            log.warn("Corpo recusado em {}: {} bytes acima do teto de {}.",
                    request.getRequestURI(), tamanho, limite);
            responderGrandeDemais(response, limite);
            return;
        }

        filterChain.doFilter(request, response);
    }

    private int limiteDe(String uri) {
        return uri != null && uri.startsWith("/api/auth/") ? LIMITE_AUTH_BYTES : LIMITE_PADRAO_BYTES;
    }

    private void responderGrandeDemais(HttpServletResponse response, int limite) throws IOException {
        response.setStatus(HttpServletResponse.SC_REQUEST_ENTITY_TOO_LARGE);
        response.setContentType("application/json");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write(objectMapper.writeValueAsString(
                ErrorResponse.of(413, "CORPO_GRANDE_DEMAIS",
                        "O conteúdo enviado é grande demais (limite de "
                        + (limite / 1024) + " KB). Reduza o texto e tente novamente.")));
    }
}
