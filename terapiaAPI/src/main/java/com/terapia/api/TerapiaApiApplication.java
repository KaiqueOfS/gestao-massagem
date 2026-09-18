package com.terapia.api;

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

    public static void main(String[] args) {
        SpringApplication.run(TerapiaApiApplication.class, args);
    }
}
