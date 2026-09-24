package com.terapia.api;

import java.util.TimeZone;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;

/**
 * UserDetailsServiceAutoConfiguration fica de fora de proposito: ela cria um
 * usuario "user" em memoria com senha aleatoria a cada boot. A autenticacao
 * aqui e por JWT contra a tabela usuarios, entao esse usuario nao serve para
 * nada — so polui o log com uma senha e abre margem para alguem habilitar
 * basic auth sem perceber que existe uma conta extra.
 */
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
public class TerapiaApiApplication {

    /**
     * Fuso de negocio: o da terapeuta, e nao o da maquina.
     *
     * Datas e horas do dominio sao locais (LocalDate/LocalTime em colunas sem
     * fuso): "sessao as 14h" e 14h em Sao Paulo. Quem decide o que e "hoje" e
     * se um horario "ja passou" e o relogio da JVM — e no Render ela roda em
     * UTC, 3h a frente. Sem isto, um horario daqui a 1h era recusado como
     * passado e o dashboard virava o dia as 21h.
     *
     * Fixado aqui, e nao por variavel de ambiente ou opcao da JVM, para valer
     * igual em todo lugar em que a aplicacao sobe: jar, Docker, spring-boot:run
     * e testes. O bloco estatico roda antes de qualquer bean — inclusive nos
     * testes, que carregam esta classe como configuracao sem passar pelo main.
     */
    private static final String FUSO_DE_NEGOCIO = "America/Sao_Paulo";

    static {
        TimeZone.setDefault(TimeZone.getTimeZone(FUSO_DE_NEGOCIO));
    }

    public static void main(String[] args) {
        SpringApplication.run(TerapiaApiApplication.class, args);
    }
}
