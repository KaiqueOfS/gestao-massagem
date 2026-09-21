package com.terapia.api.auth;

import com.terapia.api.auth.entity.RefreshTokenRepository;
import com.terapia.api.usuario.Usuario;
import com.terapia.api.usuario.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.ObjectMapper;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Testes de integracao do modulo de autenticacao.
 *
 * Roda contra o banco de desenvolvimento local (terapia-postgres na 5433),
 * mesma abordagem do MotolizeAPI. O @BeforeEach limpa os dados de teste antes
 * de cada caso para garantir isolamento.
 *
 * Pre-requisito: docker compose up em /c/ProjetoCliente/terapiaAPI.
 */
class AuthIntegrationTest extends com.terapia.api.support.IntegrationTestBase {

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired UsuarioRepository usuarioRepository;
    @Autowired RefreshTokenRepository refreshTokenRepository;
    @Autowired PasswordEncoder passwordEncoder;

    private static final String EMAIL = "terapeuta@teste.com";
    private static final String SENHA = "senhaSegura123";

    @BeforeEach
    void setUp() {
        usuarioRepository.save(new Usuario("Terapeuta Teste", EMAIL, passwordEncoder.encode(SENHA)));
    }

    @Test
    void healthEhPublico() throws Exception {
        mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void loginComCredenciaisValidasRetornaTokens() throws Exception {
        String body = objectMapper.writeValueAsString(Map.of("email", EMAIL, "senha", SENHA));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                .andExpect(jsonPath("$.email").value(EMAIL))
                .andExpect(jsonPath("$.nome").value("Terapeuta Teste"));
    }

    @Test
    void loginComSenhaErradaRetorna401() throws Exception {
        String body = objectMapper.writeValueAsString(Map.of("email", EMAIL, "senha", "senhaErrada"));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("CREDENCIAIS_INVALIDAS"));
    }

    @Test
    void loginComEmailInexistenteRetorna401() throws Exception {
        String body = objectMapper.writeValueAsString(Map.of("email", "naoexiste@teste.com", "senha", "qualquer"));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("CREDENCIAIS_INVALIDAS"));
    }

    @Test
    void rotaProtegidaSemTokenRetorna401() throws Exception {
        mockMvc.perform(get("/api/clientes"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("NAO_AUTENTICADO"));
    }

    @Test
    void rotaProtegidaComTokenValidoPassaFiltro() throws Exception {
        String loginBody = objectMapper.writeValueAsString(Map.of("email", EMAIL, "senha", SENHA));
        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody))
                .andExpect(status().isOk())
                .andReturn();

        String accessToken = objectMapper.readTree(
                loginResult.getResponse().getContentAsString()).get("accessToken").asText();

        // Com token valido, a requisicao passa o filtro JWT: deve receber 404
        // (rota nao implementada ainda) e nao 401 (nao autenticado).
        mockMvc.perform(get("/api/clientes")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(result ->
                        assertThat(result.getResponse().getStatus()).isNotEqualTo(401));
    }

    @Test
    void refreshRetornaNovoParDeTokensERevogaAnterior() throws Exception {
        // 1. Login
        String loginBody = objectMapper.writeValueAsString(Map.of("email", EMAIL, "senha", SENHA));
        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody))
                .andReturn();

        String loginJson = loginResult.getResponse().getContentAsString();
        String primeiroRefreshToken = objectMapper.readTree(loginJson).get("refreshToken").asText();

        // 2. Refresh — emite novo par
        String refreshBody = objectMapper.writeValueAsString(Map.of("refreshToken", primeiroRefreshToken));
        MvcResult refreshResult = mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(refreshBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                .andReturn();

        String novoRefreshToken = objectMapper.readTree(
                refreshResult.getResponse().getContentAsString()).get("refreshToken").asText();

        // 3. Token original deve estar revogado
        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(refreshBody))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("CREDENCIAIS_INVALIDAS"));

        // 4. Novo token ainda funciona
        String novoRefreshBody = objectMapper.writeValueAsString(Map.of("refreshToken", novoRefreshToken));
        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(novoRefreshBody))
                .andExpect(status().isOk());
    }

    @Test
    void logoutRevogaTodosOsTokens() throws Exception {
        // 1. Login
        String loginBody = objectMapper.writeValueAsString(Map.of("email", EMAIL, "senha", SENHA));
        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody))
                .andReturn();

        String refreshToken = objectMapper.readTree(
                loginResult.getResponse().getContentAsString()).get("refreshToken").asText();

        // 2. Logout — identificado pelo access token, nao pelo corpo.
        String accessToken = objectMapper.readTree(
                loginResult.getResponse().getContentAsString()).get("accessToken").asText();
        String logoutBody = objectMapper.writeValueAsString(Map.of("refreshToken", refreshToken));
        mockMvc.perform(post("/api/auth/logout")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isNoContent());

        // 3. Refresh apos logout deve ser 401
        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(logoutBody))
                .andExpect(status().isUnauthorized());
    }
}
