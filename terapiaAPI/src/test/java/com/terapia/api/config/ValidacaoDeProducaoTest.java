package com.terapia.api.config;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Producao nao pode subir com credencial de desenvolvimento.
 *
 * Teste de unidade: nao precisa de banco nem de contexto Spring, e o que
 * importa e a decisao de bloquear ou deixar passar.
 */
class ValidacaoDeProducaoTest {

    private static final String SECRET_DEV = "terapia-dev-secret-troque-isto-em-producao-1234567890";
    private static final String SECRET_FORTE = "um-segredo-forte-exclusivo-deste-ambiente-0987654321";
    private static final String ORIGENS_REAIS = "https://terapia.exemplo.com.br";

    private MockEnvironment ambiente(String... perfis) {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles(perfis);
        return env;
    }

    // -- fora de producao: nada bloqueia -------------------------------------

    @Test
    void desenvolvimentoSobeComOsValoresPadrao() {
        var validacao = new ValidacaoDeProducao(
                ambiente(), SECRET_DEV, "terapia_dev_only", "http://localhost:5173");

        assertThatCode(validacao::verificar).doesNotThrowAnyException();
    }

    // -- producao: cada credencial de dev barra o startup --------------------

    @Test
    void producaoComSecretDeDesenvolvimentoNaoSobe() {
        var validacao = new ValidacaoDeProducao(
                ambiente("prod"), SECRET_DEV, "senha-real", ORIGENS_REAIS);

        assertThatThrownBy(validacao::verificar)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT_SECRET");
    }

    @Test
    void producaoComSenhaDeBancoDeDesenvolvimentoNaoSobe() {
        var validacao = new ValidacaoDeProducao(
                ambiente("prod"), SECRET_FORTE, "terapia_dev_only", ORIGENS_REAIS);

        assertThatThrownBy(validacao::verificar)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("DB_PASSWORD");
    }

    @Test
    void producaoComCorsEmLocalhostNaoSobe() {
        var validacao = new ValidacaoDeProducao(
                ambiente("prod"), SECRET_FORTE, "senha-real", "http://localhost:5173");

        assertThatThrownBy(validacao::verificar)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("localhost");
    }

    @Test
    void producaoComCorsCuringaNaoSobe() {
        var validacao = new ValidacaoDeProducao(
                ambiente("prod"), SECRET_FORTE, "senha-real", "*");

        assertThatThrownBy(validacao::verificar)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("CORS_ALLOWED_ORIGINS");
    }

    @Test
    void producaoComCorsVazioNaoSobe() {
        var validacao = new ValidacaoDeProducao(
                ambiente("prod"), SECRET_FORTE, "senha-real", "");

        assertThatThrownBy(validacao::verificar)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("CORS_ALLOWED_ORIGINS");
    }

    @Test
    void producaoConfiguradaCorretamenteSobe() {
        var validacao = new ValidacaoDeProducao(
                ambiente("prod"), SECRET_FORTE, "senha-real", ORIGENS_REAIS);

        assertThatCode(validacao::verificar).doesNotThrowAnyException();
    }
}
