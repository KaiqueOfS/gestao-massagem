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
 * O que torna a sessao confiavel alem da assinatura do JWT.
 *
 * Estes casos cobrem duas brechas encontradas em auditoria: um token assinado
 * para uma conta inexistente era aceito, e o logout nao encerrava a sessao
 * porque o access token e stateless.
 */
class SessaoIntegrationTest extends IntegrationTestBase {

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired UsuarioRepository usuarioRepository;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired JwtService jwtService;

    private static final String EMAIL = "terapeuta@teste.com";
    private static final String SENHA = "senhaSegura123";

    @BeforeEach
    void setUp() {
        usuarioRepository.save(new Usuario("Terapeuta Teste", EMAIL, passwordEncoder.encode(SENHA)));
    }

    @Test
    void tokenAssinadoParaContaInexistenteEhRecusado() throws Exception {
        // Assinatura valida — o que falta e a conta existir.
        String token = jwtService.gerarAccessToken("fantasma@naoexiste.com");

        mockMvc.perform(get("/api/clientes").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void logoutInvalidaOAccessTokenImediatamente() throws Exception {
        Map<String, String> sessao = login();
        String accessToken = sessao.get("accessToken");

        mockMvc.perform(get("/api/clientes").header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/auth/logout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("refreshToken", sessao.get("refreshToken")))))
                .andExpect(status().isNoContent());

        // O access token nao pode sobreviver ao logout — nem por um minuto.
        mockMvc.perform(get("/api/clientes").header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void dadoClinicoNaoFicaAcessivelDepoisDoLogout() throws Exception {
        Map<String, String> sessao = login();
        String accessToken = sessao.get("accessToken");

        mockMvc.perform(post("/api/auth/logout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("refreshToken", sessao.get("refreshToken")))));

        mockMvc.perform(get("/api/clientes/" + java.util.UUID.randomUUID() + "/prontuarios")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/dashboard").header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void loginDepoisDoLogoutVoltaAFuncionar() throws Exception {
        Map<String, String> primeira = login();

        mockMvc.perform(post("/api/auth/logout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("refreshToken", primeira.get("refreshToken")))));

        // A marca de invalidacao nao pode barrar a sessao nova.
        Map<String, String> segunda = login();
        mockMvc.perform(get("/api/clientes").header("Authorization", "Bearer " + segunda.get("accessToken")))
                .andExpect(status().isOk());
    }

    @Test
    void contaRemovidaDerrubaOsTokensJaEmitidos() throws Exception {
        Map<String, String> sessao = login();
        String accessToken = sessao.get("accessToken");

        usuarioRepository.deleteAll();

        mockMvc.perform(get("/api/clientes").header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isUnauthorized());
    }

    @SuppressWarnings("unchecked")
    private Map<String, String> login() throws Exception {
        MvcResult resultado = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("email", EMAIL, "senha", SENHA))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readValue(resultado.getResponse().getContentAsString(), Map.class);
    }
}
