package com.terapia.api.common.exception;

import com.terapia.api.common.RequestLogFilter;
import java.time.Instant;
import java.util.List;
import org.slf4j.MDC;

/**
 * Corpo padrao de erro. {@code requestId} e o mesmo identificador que o
 * RequestLogFilter poe no cabecalho X-Request-Id e em toda linha de log da
 * requisicao: com ele, "deu erro as 14h" vira uma busca no log em vez de um
 * palpite. E nulo so fora de uma requisicao HTTP (testes unitarios).
 */
public record ErrorResponse(
        Instant timestamp,
        int status,
        String error,
        String message,
        List<String> details,
        String requestId) {

    public static ErrorResponse of(int status, String error, String message) {
        return of(status, error, message, List.of());
    }

    public static ErrorResponse of(int status, String error, String message, List<String> details) {
        return new ErrorResponse(Instant.now(), status, error, message, details,
                MDC.get(RequestLogFilter.CHAVE_MDC));
    }
}
