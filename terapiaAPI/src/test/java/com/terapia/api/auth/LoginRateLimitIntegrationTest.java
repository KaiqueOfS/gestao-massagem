package com.terapia.api.auth;

import com.terapia.api.support.IntegrationTestBase;
import com.terapia.api.usuario.Usuario;
import com.terapia.api.usuario.UsuarioRepository;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Protecao contra forca bruta no login.
 *
 * Limite baixado a 3 tentativas nesta classe para o teste ser rapido; em
 * producao o padrao e 5 tentativas com bloqueio de 15 minutos.
 */
@TestPropertySource(properties = {
        "app.login.max-tentativas=3",
        "app.login.bloqueio-minutos=15"
})
class LoginRateLimitIntegrationTest extends IntegrationTestBase {

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired UsuarioRepository usuarioRepository;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired LoginRateLimiter rateLimiter;

    private static final String EMAIL = "terapeuta@teste.com";
    private static final String SENHA = "senhaSegura123";

    @BeforeEach
    void setUp() {
        usuarioRepository.save(new Usuario("Terapeuta Teste", EMAIL, passwordEncoder.encode(SENHA)));
        // O contador vive em memoria e sobrevive entre testes da mesma classe.
        rateLimiter.registrarSucesso(EMAIL, "127.0.0.1");
        rateLimiter.registrarSucesso("naoexiste@teste.com", "127.0.0.1");
    }

    @Test
    void aposOLimiteDeTentativasOLoginRetorna429() throws Exception {
        for (int i = 0; i < 3; i++) {
            tentarLogin(EMAIL, "senhaErrada").andExpect(status().isUnauthorized());
        }

        tentarLogin(EMAIL, "senhaErrada")
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.error").value("MUITAS_TENTATIVAS"));
    }

    @Test
    void bloqueioValeTambemParaASenhaCorreta() throws Exception {
        for (int i = 0; i < 3; i++) {
            tentarLogin(EMAIL, "senhaErrada").andExpect(status().isUnauthorized());
        }

        // Adivinhar a senha depois do bloqueio nao adianta enquanto ele durar.
        tentarLogin(EMAIL, SENHA).andExpect(status().isTooManyRequests());
    }

    @Test
    void loginBemSucedidoZeraOContador() throws Exception {
        tentarLogin(EMAIL, "senhaErrada").andExpect(status().isUnauthorized());
        tentarLogin(EMAIL, "senhaErrada").andExpect(status().isUnauthorized());

        tentarLogin(EMAIL, SENHA).andExpect(status().isOk());

        // Contador zerado: tres novas falhas ainda cabem antes do bloqueio.
        tentarLogin(EMAIL, "senhaErrada").andExpect(status().isUnauthorized());
        tentarLogin(EMAIL, "senhaErrada").andExpect(status().isUnauthorized());
        tentarLogin(EMAIL, "senhaErrada").andExpect(status().isUnauthorized());
    }

    @Test
    void emailInexistenteTambemEhContado() throws Exception {
        for (int i = 0; i < 3; i++) {
            tentarLogin("naoexiste@teste.com", "qualquer")
                    .andExpect(status().isUnauthorized())
                    // A mensagem nao revela se o email existe.
                    .andExpect(jsonPath("$.message").value("E-mail ou senha inválidos."));
        }

        tentarLogin("naoexiste@teste.com", "qualquer")
                .andExpect(status().isTooManyRequests());
    }

    private org.springframework.test.web.servlet.ResultActions tentarLogin(String email, String senha)
            throws Exception {
        return mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("email", email, "senha", senha))));
    }
}
