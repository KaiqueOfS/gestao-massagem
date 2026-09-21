package com.terapia.api.auth;

import com.terapia.api.support.IntegrationTestBase;
import com.terapia.api.usuario.Usuario;
import com.terapia.api.usuario.UsuarioRepository;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Um refresh token vale exatamente uma renovacao.
 *
 * O caso que estes testes fecham: a rotacao lia o token, conferia se estava
 * valido e so entao revogava. Duas renovacoes simultaneas com o MESMO token
 * liam "valido" as duas e o sistema emitia DUAS sessoes independentes — as
 * duas com access token funcionando e refresh proprio. Um token roubado
 * usado no mesmo instante virava sessao paralela permanente.
 *
 * A correcao move a decisao para o banco: UPDATE condicional que so muda a
 * linha se ela ainda estiver valida. Quem muda a linha consome o token.
 */
class RotacaoDeRefreshTokenTest extends IntegrationTestBase {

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
    void refreshNormalDevolveParNovo() throws Exception {
        Map<String, String> sessao = login();

        MvcResult r = refresh(sessao.get("refreshToken")).andExpect(status().isOk()).andReturn();
        var json = objectMapper.readTree(r.getResponse().getContentAsString());

        assertTrue(json.has("accessToken"));
        assertTrue(json.has("refreshToken"));
        org.junit.jupiter.api.Assertions.assertNotEquals(
                sessao.get("refreshToken"), json.get("refreshToken").asText(),
                "A rotacao precisa emitir um refresh token novo.");
    }

    @Test
    void refreshRepetidoComOMesmoTokenEhRecusado() throws Exception {
        Map<String, String> sessao = login();

        refresh(sessao.get("refreshToken")).andExpect(status().isOk());
        refresh(sessao.get("refreshToken")).andExpect(status().isUnauthorized());
    }

    @Test
    void tokenAntigoNaoFuncionaDepoisDaRotacao() throws Exception {
        Map<String, String> sessao = login();

        MvcResult r = refresh(sessao.get("refreshToken")).andExpect(status().isOk()).andReturn();
        String novo = objectMapper.readTree(r.getResponse().getContentAsString())
                .get("refreshToken").asText();

        refresh(sessao.get("refreshToken")).andExpect(status().isUnauthorized());
        // O novo continua valendo: recusar o antigo nao pode derrubar a sessao legitima.
        refresh(novo).andExpect(status().isOk());
    }

    @Test
    void refreshDepoisDeRevogadoPeloLogoutEhRecusado() throws Exception {
        Map<String, String> sessao = login();

        mockMvc.perform(post("/api/auth/logout")
                .header("Authorization", "Bearer " + sessao.get("accessToken")));

        refresh(sessao.get("refreshToken")).andExpect(status().isUnauthorized());
    }

    @Test
    void refreshComTokenInexistenteEhRecusado() throws Exception {
        refresh("nao-existe-este-token").andExpect(status().isUnauthorized());
    }

    /**
     * A corrida propriamente dita: oito renovacoes disparadas ao mesmo tempo
     * com o mesmo token. Exatamente uma pode vencer.
     */
    @Test
    void refreshConcorrenteComOMesmoTokenSoPodeVencerUmaVez() throws Exception {
        Map<String, String> sessao = login();
        String token = sessao.get("refreshToken");

        int tentativas = 8;
        ExecutorService pool = Executors.newFixedThreadPool(tentativas);
        try {
            List<Callable<Integer>> chamadas = new java.util.ArrayList<>();
            for (int i = 0; i < tentativas; i++) {
                chamadas.add(() -> refresh(token).andReturn().getResponse().getStatus());
            }

            List<Future<Integer>> resultados = pool.invokeAll(chamadas);

            long sucessos = 0;
            for (Future<Integer> f : resultados) {
                if (f.get() == 200) {
                    sucessos++;
                }
            }

            assertEquals(1, sucessos,
                    "Um refresh token so pode ser consumido uma vez, mesmo sob concorrencia. "
                    + "Mais de um sucesso significa duas sessoes vivas a partir de um token.");
        } finally {
            pool.shutdownNow();
        }
    }

    private org.springframework.test.web.servlet.ResultActions refresh(String refreshToken)
            throws Exception {
        return mockMvc.perform(post("/api/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("refreshToken", refreshToken))));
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
