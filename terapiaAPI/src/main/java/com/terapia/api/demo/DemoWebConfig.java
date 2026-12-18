package com.terapia.api.demo;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Na demo o jar tambem serve o frontend (ver Dockerfile.demo): o bundle fica em
 * classpath:/static e o navegador o pede sem token.
 *
 * O SecurityConfig exige JWT para tudo que nao seja login/refresh/ping, o que
 * bloquearia ate o index.html. Em vez de afrouxar aquele arquivo (que vale para
 * producao), esta segunda cadeia, de ordem mais alta, so cobre GET/HEAD fora de
 * /api. Tudo sob /api, e qualquer escrita, continua na cadeia do SecurityConfig.
 */
@Configuration
@Profile("demo")
public class DemoWebConfig {

    @Bean
    @Order(Ordered.HIGHEST_PRECEDENCE)
    public SecurityFilterChain arquivosDoFrontendNaDemo(HttpSecurity http) throws Exception {
        http
                .securityMatcher(DemoWebConfig::ehLeituraDeArquivoDoFrontend)
                .authorizeHttpRequests(auth -> auth.anyRequest().permitAll())
                .csrf(csrf -> csrf.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS));
        return http.build();
    }

    /** So GET/HEAD e so fora de /api. */
    static boolean ehLeituraDeArquivoDoFrontend(HttpServletRequest request) {
        String metodo = request.getMethod();
        if (!"GET".equals(metodo) && !"HEAD".equals(metodo)) {
            return false;
        }
        String caminho = request.getRequestURI();
        return !(caminho.equals("/api") || caminho.startsWith("/api/"));
    }
}
