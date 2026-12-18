package com.terapia.api.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

class ValidacaoDeDemoTest {

    private static final String SEGREDO_OK = "um-segredo-qualquer-com-mais-de-32-caracteres";
    private static final String URL_H2 = "jdbc:h2:mem:terapia_demo;DB_CLOSE_DELAY=-1";
    private static final String SENHA_OK = "senha-da-demo-123";

    private static ValidacaoDeDemo com(String segredo, String url, String senha) {
        return new ValidacaoDeDemo(segredo, url, senha);
    }

    @Test
    void aceitaConfiguracaoCorreta() {
        assertThatCode(() -> com(SEGREDO_OK, URL_H2, SENHA_OK).verificar()).doesNotThrowAnyException();
    }

    /**
     * A ameaca real: ddl-auto=create apagaria as tabelas de um banco de verdade, e
     * variavel de ambiente (SPRING_DATASOURCE_URL) vence o arquivo de configuracao.
     */
    @Test
    void recusaBancoQueNaoSejaH2EmMemoria() {
        for (String url : new String[] {
                "jdbc:postgresql://db.exemplo.com:5432/terapia",
                "jdbc:h2:file:./dados/terapia",
                "jdbc:h2:tcp://servidor/terapia",
                ""}) {
            assertThatThrownBy(() -> com(SEGREDO_OK, url, SENHA_OK).verificar())
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("H2 em memoria");
        }
    }

    @Test
    void recusaOSegredoDeDesenvolvimentoQueEstaNoRepositorio() {
        assertThatThrownBy(() -> com(ValidacaoDeProducao.SECRET_DE_DESENVOLVIMENTO, URL_H2, SENHA_OK).verificar())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT_SECRET");
    }

    @Test
    void recusaSegredoCurtoOuVazio() {
        for (String segredo : new String[] {"", "curto", "x".repeat(31)}) {
            assertThatThrownBy(() -> com(segredo, URL_H2, SENHA_OK).verificar())
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("JWT_SECRET");
        }
    }

    @Test
    void aceitaSegredoNoLimiteMinimo() {
        assertThatCode(() -> com("x".repeat(32), URL_H2, SENHA_OK).verificar()).doesNotThrowAnyException();
    }

    @Test
    void recusaSenhaDemoVaziaOuCurta() {
        for (String senha : new String[] {"", "1234567"}) {
            assertThatThrownBy(() -> com(SEGREDO_OK, URL_H2, senha).verificar())
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("DEMO_PASSWORD");
        }
    }

    // --- quando a validacao roda -------------------------------------------------

    /** Marca se algum bean "da aplicacao" chegou a ser criado. */
    static final AtomicBoolean beanCriado = new AtomicBoolean();

    @Configuration
    static class ComUmBeanQualquer {
        @Bean
        Object beanQueRepresentaOHibernate() {
            beanCriado.set(true);
            return new Object();
        }
    }

    private ApplicationContextRunner contexto(String perfil, String url) {
        return new ApplicationContextRunner()
                .withUserConfiguration(ValidacaoDeDemoConfig.class, ComUmBeanQualquer.class)
                .withPropertyValues(
                        "spring.profiles.active=" + perfil,
                        "jwt.secret=" + SEGREDO_OK,
                        "spring.datasource.url=" + url,
                        "app.demo.senha=" + SENHA_OK);
    }

    /**
     * O ponto do teste: com a configuracao recusada, NENHUM outro bean e criado.
     * Se a validacao rodasse depois (um @PostConstruct, por exemplo), o
     * entityManagerFactory real ja teria rodado ddl-auto=create no banco errado.
     */
    @Test
    void recusaAConfiguracaoAntesDeCriarQualquerBean() {
        beanCriado.set(false);

        contexto("demo", "jdbc:postgresql://db.exemplo.com:5432/terapia").run(contexto -> {
            assertThat(contexto).hasFailed();
            assertThat(contexto.getStartupFailure())
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("H2 em memoria");
        });
        assertThat(beanCriado).as("algum bean foi criado antes da validacao").isFalse();
    }

    @Test
    void comAConfiguracaoCorretaOContextoSobe() {
        beanCriado.set(false);

        contexto("demo", URL_H2).run(contexto -> assertThat(contexto).hasNotFailed());
        assertThat(beanCriado).isTrue();
    }

    @Test
    void foraDoPerfilDemoNadaEValidado() {
        beanCriado.set(false);

        // Mesma configuracao "errada", mas sem o perfil: a classe nem entra no contexto.
        new ApplicationContextRunner()
                .withUserConfiguration(ValidacaoDeDemoConfig.class, ComUmBeanQualquer.class)
                .withPropertyValues("jwt.secret=" + SEGREDO_OK,
                        "spring.datasource.url=jdbc:postgresql://db.exemplo.com:5432/terapia",
                        "app.demo.senha=" + SENHA_OK)
                .run(contexto -> assertThat(contexto).hasNotFailed());
    }
}
