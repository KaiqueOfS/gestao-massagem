package com.terapia.api.config;

import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;

/**
 * Dispara a ValidacaoDeDemo antes de qualquer bean ser criado.
 *
 * Um @PostConstruct nao serve: nao ha ordem garantida entre ele e o
 * entityManagerFactory, e este, com ddl-auto=create, ja teria apagado e recriado
 * as tabelas do banco apontado pela URL quando a validacao chegasse. Um
 * BeanFactoryPostProcessor roda antes da criacao de qualquer bean — inclusive
 * do DataSource — entao nenhuma conexao e aberta com a configuracao recusada.
 *
 * O metodo e static de proposito: um @Bean de BeanFactoryPostProcessor nao pode
 * depender da instancia desta classe, que so existiria depois dele.
 */
@Configuration
@Profile("demo")
public class ValidacaoDeDemoConfig {

    @Bean
    public static BeanFactoryPostProcessor validarAntesDeCriarQualquerBean(Environment ambiente) {
        return beanFactory -> new ValidacaoDeDemo(
                ambiente.getRequiredProperty("jwt.secret"),
                ambiente.getRequiredProperty("spring.datasource.url"),
                ambiente.getRequiredProperty("app.demo.senha")).verificar();
    }
}
