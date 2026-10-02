package com.terapia.api.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.cors.CorsConfiguration;

class CorsConfigTest {

    private CorsConfiguration configuracao(List<String> origens) {
        var fonte = new SecurityConfig().corsConfigurationSource(origens);
        return fonte.getCorsConfiguration(new MockHttpServletRequest("OPTIONS", "/api/dashboard"));
    }

    @Test
    void preflightPodeSerCacheado() {
        assertThat(configuracao(List.of("https://app.exemplo.test")).getMaxAge()).isEqualTo(3600L);
    }

    @Test
    void identificadorDaRequisicaoPodeSerLidoPelaTela() {
        assertThat(configuracao(List.of("https://app.exemplo.test")).getExposedHeaders())
                .containsExactly("X-Request-Id");
    }

    @Test
    void origemContinuaRestrita() {
        CorsConfiguration config = configuracao(List.of("https://app.exemplo.test"));

        assertThat(config.checkOrigin("https://app.exemplo.test")).isNotNull();
        assertThat(config.checkOrigin("https://outro.test")).isNull();
        assertThat(config.getAllowedOrigins()).doesNotContain("*");
    }
}
