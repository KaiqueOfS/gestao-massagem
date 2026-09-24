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
        "app.login.max-tentativas-por-conta=6",
        "app.login.bloqueio-minutos=15",
        // Como no Render: um proxy confiavel a frente, que acrescenta ao fim do
        // X-Forwarded-For o IP de quem se conectou a ele.
        "app.login.proxies-confiaveis=1"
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
        rateLimiter.limparTudo();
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

    /**
     * O caso da auditoria: o cliente escreve o que quiser no X-Forwarded-For e
     * o proxy so acrescenta. Trocar o valor forjado a cada tentativa zerava o
     * contador, porque a chave usava o primeiro elemento da lista.
     */
    @Test
    void xForwardedForForjadoNaoContornaOBloqueio() throws Exception {
        for (int i = 0; i < 3; i++) {
            tentarLoginDe("10.0.0." + i + ", 203.0.113.10", EMAIL, "senhaErrada")
                    .andExpect(status().isUnauthorized());
        }

        tentarLoginDe("10.0.0.99, 203.0.113.10", EMAIL, "senhaErrada")
                .andExpect(status().isTooManyRequests());
        tentarLoginDe("203.0.113.10", EMAIL, SENHA)
                .andExpect(status().isTooManyRequests());
    }

    /**
     * Origem de verdade diferente a cada tentativa (rede distribuida, ou um
     * proxy mal configurado que torne o IP inconfiavel): o teto por conta
     * segura, porque nao depende de IP.
     */
    @Test
    void trocarDeOrigemNaoPassaDoTetoDaConta() throws Exception {
        for (int i = 0; i < 6; i++) {
            tentarLoginDe("198.51.100." + i, EMAIL, "senhaErrada")
                    .andExpect(status().isUnauthorized());
        }

        tentarLoginDe("198.51.100.200", EMAIL, SENHA)
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.error").value("MUITAS_TENTATIVAS"));
    }

    @Test
    void bloqueioDeUmaContaNaoAfetaOutraNaMesmaOrigem() throws Exception {
        usuarioRepository.save(new Usuario("Outra Pessoa", "outra@teste.com", passwordEncoder.encode(SENHA)));
        for (int i = 0; i < 3; i++) {
            tentarLoginDe("192.0.2.7", EMAIL, "senhaErrada").andExpect(status().isUnauthorized());
        }
        tentarLoginDe("192.0.2.7", EMAIL, SENHA).andExpect(status().isTooManyRequests());

        tentarLoginDe("192.0.2.7", "outra@teste.com", SENHA).andExpect(status().isOk());
    }

    private org.springframework.test.web.servlet.ResultActions tentarLoginDe(String xForwardedFor,
            String email, String senha) throws Exception {
        return mockMvc.perform(post("/api/auth/login")
                .header("X-Forwarded-For", xForwardedFor)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("email", email, "senha", senha))));
    }

    private org.springframework.test.web.servlet.ResultActions tentarLogin(String email, String senha)
            throws Exception {
        return mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("email", email, "senha", senha))));
    }
}
