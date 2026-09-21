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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.ObjectMapper;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * O logout revoga pela identidade autenticada.
 *
 * O caso que estes testes fecham: a auditoria mostrou que um logout com
 * refresh token que nao conferia devolvia 204 e NAO revogava nada — a
 * terapeuta via "saiu" e a sessao continuava aberta no servidor. A identidade
 * vinha do corpo da requisicao; agora vem do access token ja validado.
 */
class LogoutIntegrationTest extends IntegrationTestBase {

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired UsuarioRepository usuarioRepository;
    @Autowired PasswordEncoder passwordEncoder;

    private static final String EMAIL = "terapeuta@teste.com";
    private static final String SENHA = "senhaSegura123";

    @BeforeEach
    void setUp() {
        usuarioRepository.save(new Usuario("Terapeuta Teste", EMAIL, passwordEncoder.encode(SENHA)));
    }

    @Test
    void logoutNormalEncerraASessao() throws Exception {
        Map<String, String> sessao = login();

        mockMvc.perform(post("/api/auth/logout")
                        .header("Authorization", "Bearer " + sessao.get("accessToken")))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/clientes")
                        .header("Authorization", "Bearer " + sessao.get("accessToken")))
                .andExpect(status().isUnauthorized());
    }

    /**
     * O caso do bug: refresh token que nao confere nao pode fazer o logout
     * virar no-op. Autenticada, a sessao termina de qualquer jeito.
     */
    @Test
    void logoutComRefreshTokenInvalidoAindaAssimEncerraASessao() throws Exception {
        Map<String, String> sessao = login();

        mockMvc.perform(post("/api/auth/logout")
                        .header("Authorization", "Bearer " + sessao.get("accessToken"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("refreshToken", "valor-que-nao-existe"))))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/clientes")
                        .header("Authorization", "Bearer " + sessao.get("accessToken")))
                .andExpect(status().isUnauthorized());

        // E o refresh token legitimo tambem morreu junto.
        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("refreshToken", sessao.get("refreshToken")))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void logoutSemAutenticacaoEhRecusado() throws Exception {
        mockMvc.perform(post("/api/auth/logout"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void logoutDepoisDeSessaoJaRevogadaEhRecusadoPorFaltaDeAutenticacao() throws Exception {
        Map<String, String> sessao = login();

        mockMvc.perform(post("/api/auth/logout")
                        .header("Authorization", "Bearer " + sessao.get("accessToken")))
                .andExpect(status().isNoContent());

        // Segundo logout com o mesmo token: ele ja nao autentica mais.
        mockMvc.perform(post("/api/auth/logout")
                        .header("Authorization", "Bearer " + sessao.get("accessToken")))
                .andExpect(status().isUnauthorized());
    }

    /**
     * A resposta nao pode variar conforme o refresh token exista ou nao: isso
     * transformaria o endpoint num oraculo para descobrir tokens validos.
     */
    @Test
    void respostaNaoRevelaSeORefreshTokenExiste() throws Exception {
        Map<String, String> comTokenValido = login();
        int statusComValido = mockMvc.perform(post("/api/auth/logout")
                        .header("Authorization", "Bearer " + comTokenValido.get("accessToken"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("refreshToken", comTokenValido.get("refreshToken")))))
                .andReturn().getResponse().getStatus();

        Map<String, String> comTokenFalso = login();
        int statusComFalso = mockMvc.perform(post("/api/auth/logout")
                        .header("Authorization", "Bearer " + comTokenFalso.get("accessToken"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("refreshToken", "inexistente"))))
                .andReturn().getResponse().getStatus();

        org.junit.jupiter.api.Assertions.assertEquals(statusComValido, statusComFalso,
                "O status do logout nao pode depender da existencia do refresh token.");
    }

    private Map<String, String> login() throws Exception {
        MvcResult r = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("email", EMAIL, "senha", SENHA))))
                .andExpect(status().isOk())
                .andReturn();
        var json = objectMapper.readTree(r.getResponse().getContentAsString());
        return Map.of(
                "accessToken", json.get("accessToken").asText(),
                "refreshToken", json.get("refreshToken").asText());
    }
}
