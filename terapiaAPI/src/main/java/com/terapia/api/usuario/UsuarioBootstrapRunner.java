package com.terapia.api.usuario;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Cria a conta da terapeuta na primeira execucao, se a tabela usuarios
 * estiver vazia e as duas variaveis de ambiente existirem.
 *
 * Nunca armazena senha em texto puro no codigo ou em migration; o hash BCrypt
 * e gerado em tempo de execucao a partir de ADMIN_BOOTSTRAP_PASSWORD.
 *
 * Variaveis: ADMIN_BOOTSTRAP_EMAIL, ADMIN_BOOTSTRAP_PASSWORD.
 *
 * Nao existe no perfil demo: la a unica conta e a da demonstracao, criada pelo
 * DemoSeeder. Sem isto, uma ADMIN_BOOTSTRAP_* esquecida no ambiente da demo
 * criaria uma segunda conta, com senha que nao e a da demo.
 */
@Component
@Profile("!demo")
public class UsuarioBootstrapRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(UsuarioBootstrapRunner.class);

    private final UsuarioRepository usuarioRepository;
    private final PasswordEncoder passwordEncoder;
    private final String bootstrapEmail;
    private final String bootstrapPassword;
    private final String bootstrapNome;

    public UsuarioBootstrapRunner(UsuarioRepository usuarioRepository,
            PasswordEncoder passwordEncoder,
            @Value("${ADMIN_BOOTSTRAP_EMAIL:}") String bootstrapEmail,
            @Value("${ADMIN_BOOTSTRAP_PASSWORD:}") String bootstrapPassword,
            @Value("${ADMIN_BOOTSTRAP_NOME:Terapeuta}") String bootstrapNome) {
        this.usuarioRepository = usuarioRepository;
        this.passwordEncoder = passwordEncoder;
        this.bootstrapEmail = bootstrapEmail;
        this.bootstrapPassword = bootstrapPassword;
        this.bootstrapNome = bootstrapNome;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (bootstrapEmail.isBlank() || bootstrapPassword.isBlank()) {
            return;
        }
        if (usuarioRepository.count() > 0) {
            return;
        }

        String senhaHash = passwordEncoder.encode(bootstrapPassword);
        Usuario usuario = new Usuario(bootstrapNome, bootstrapEmail, senhaHash);
        usuarioRepository.save(usuario);

        log.info("Conta inicial da terapeuta criada.");
    }
}
