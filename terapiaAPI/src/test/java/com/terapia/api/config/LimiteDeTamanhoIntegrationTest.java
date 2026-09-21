package com.terapia.api.config;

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

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Teto de tamanho do corpo da requisicao.
 *
 * O caso que estes testes fecham: a auditoria enviou 50 MB para /api/auth/login
 * — rota publica, sem autenticacao — e o sistema parseou tudo antes de
 * responder 401. Repetir isso em paralelo consumia a instancia sem credencial
 * nenhuma.
 */
class LimiteDeTamanhoIntegrationTest extends IntegrationTestBase {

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
    void loginDeTamanhoNormalPassa() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("email", EMAIL, "senha", SENHA))))
                .andExpect(status().isOk());
    }

    /** Logo abaixo do teto de 8 KB: precisa continuar sendo processado. */
    @Test
    void loginProximoDoLimitePassaPeloFiltro() throws Exception {
        String emailLongo = "a".repeat(7 * 1024) + "@teste.com";
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("email", emailLongo, "senha", SENHA))))
                // Passou do filtro de tamanho: o 401 vem da regra de credencial.
                .andExpect(status().isUnauthorized());
    }

    @Test
    void loginAcimaDoLimiteEhRecusadoCom413() throws Exception {
        String gigante = "a".repeat(64 * 1024);
        MvcResult r = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("email", gigante, "senha", SENHA))))
                .andExpect(status().isPayloadTooLarge())
                .andExpect(jsonPath("$.error").value("CORPO_GRANDE_DEMAIS"))
                .andReturn();

        // Recusa controlada: mensagem util, sem stacktrace nem detalhe interno.
        String corpo = r.getResponse().getContentAsString();
        assertFalse(corpo.contains("Exception"), "A resposta nao pode vazar excecao.");
        assertFalse(corpo.contains("java."), "A resposta nao pode vazar classe interna.");
    }

    @Test
    void rotaAutenticadaAcimaDoLimiteEhRecusadaCom413() throws Exception {
        String token = login();
        String gigante = "a".repeat(256 * 1024);

        mockMvc.perform(post("/api/clientes")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("nome", "QA", "observacoes", gigante))))
                .andExpect(status().isPayloadTooLarge());
    }

    /**
     * Abaixo do teto do filtro, mas acima do @Size do campo: quem recusa aqui
     * e a validacao, com a mensagem do campo. As duas camadas se completam.
     */
    @Test
    void textoAcimaDoLimiteDoCampoEhRecusadoPelaValidacao() throws Exception {
        String token = login();
        String longo = "a".repeat(5000);

        mockMvc.perform(post("/api/clientes")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("nome", "QA", "observacoes", longo))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("DADOS_INVALIDOS"));
    }

    private String login() throws Exception {
        MvcResult r = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("email", EMAIL, "senha", SENHA))))
                .andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString())
                .get("accessToken").asText();
    }
}
