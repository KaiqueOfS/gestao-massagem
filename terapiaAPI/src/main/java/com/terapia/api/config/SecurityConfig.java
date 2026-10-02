package com.terapia.api.config;

import com.terapia.api.auth.JwtAuthenticationFilter;
import com.terapia.api.auth.JwtService;
import com.terapia.api.auth.RestAuthenticationEntryPoint;
import com.terapia.api.common.RequestLogFilter;
import com.terapia.api.usuario.UsuarioRepository;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import tools.jackson.databind.ObjectMapper;

/**
 * - /api/health : publica (verificacao manual; consulta o banco)
 * - /api/ping   : publica (keep-alive e health check do Render; nao toca no banco)
 * - /api/auth/** : publica (login, refresh, logout)
 * - todo o resto : exige JWT valido
 *
 * Sem roles: a terapeuta e a unica usuaria e tem acesso total a tudo.
 * CORS configurado a partir de app.cors.allowed-origins (sobrescrito em
 * producao com o dominio do frontend no Render).
 */
@Configuration
public class SecurityConfig {

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http,
            JwtService jwtService,
            UsuarioRepository usuarioRepository,
            RestAuthenticationEntryPoint entryPoint,
            ObjectMapper objectMapper) throws Exception {
        http
                .cors(Customizer.withDefaults())
                .csrf(csrf -> csrf.disable())
                // A API e stateless: quem autentica e o JWT do header. Sem esta
                // linha o Spring abria sessao HTTP e emitia JSESSIONID no
                // caminho de erro — cookie que a aplicacao nunca usa e que,
                // com CSRF desligado, e superficie que nao precisa existir.
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(ex -> ex.authenticationEntryPoint(entryPoint))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/health", "/api/ping").permitAll()
                        // Apenas login e refresh sao publicos. O logout precisa
                        // saber QUEM esta saindo: derivar a identidade so do
                        // refresh token fazia o logout devolver 204 sem revogar
                        // nada quando o token nao conferia.
                        .requestMatchers("/api/auth/login", "/api/auth/refresh").permitAll()
                        .anyRequest().authenticated())
                .addFilterBefore(
                        new JwtAuthenticationFilter(jwtService, usuarioRepository, objectMapper),
                        UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource(
            @Value("${app.cors.allowed-origins}") List<String> allowedOrigins) {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(allowedOrigins);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
        config.setAllowCredentials(true);
        // Sem maxAge o Spring nao envia Access-Control-Max-Age e o Chrome
        // assume 5 s: na pratica todo pedido com Authorization/JSON repete o
        // OPTIONS (um round trip inteiro ate o Render, ~0,2-0,45 s medidos).
        // 1 h e seguro: o cache vale por origem+URL e so repete a mesma
        // resposta de permissao; mudar CORS_ALLOWED_ORIGINS vale apos expirar.
        config.setMaxAge(3600L);
        // O navegador so deixa o JavaScript ler cabecalhos listados aqui. O
        // X-Request-Id permite a tela mostrar o codigo do erro para a terapeuta
        // informar, e o suporte achar a requisicao no log.
        config.setExposedHeaders(List.of(RequestLogFilter.CABECALHO));

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
