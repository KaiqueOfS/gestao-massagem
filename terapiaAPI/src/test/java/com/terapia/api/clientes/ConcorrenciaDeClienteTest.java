package com.terapia.api.clientes;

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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Edicao concorrente do mesmo cadastro.
 *
 * O caso que estes testes fecham: duas edicoes simultaneas gravavam as duas, e
 * a segunda apagava em silencio o que a primeira escreveu. Ninguem era avisado
 * — a alteracao simplesmente desaparecia.
 *
 * Agora quem salva informa de qual versao partiu. Se o cadastro avancou, a
 * gravacao e recusada com 409 e o texto digitado NAO e perdido: continua na
 * tela para ser reaplicado.
 */
class ConcorrenciaDeClienteTest extends IntegrationTestBase {

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired UsuarioRepository usuarioRepository;
    @Autowired PasswordEncoder passwordEncoder;

    private static final String EMAIL = "terapeuta@teste.com";
    private static final String SENHA = "senhaSegura123";

    private String token;

    @BeforeEach
    void setUp() throws Exception {
        usuarioRepository.save(new Usuario("Terapeuta Teste", EMAIL, passwordEncoder.encode(SENHA)));
        token = login();
    }

    @Test
    void respostaDoClienteTrazAVersao() throws Exception {
        criarCliente("Ana Paula")
                .andExpect(jsonPath("$.versao").value(0));
    }

    @Test
    void edicaoComVersaoCorretaFunciona() throws Exception {
        var cliente = criarEObter("Bruno Lima");

        atualizar(cliente.get("id").asText(), "Bruno Lima Souza", cliente.get("versao").asLong())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nome").value("Bruno Lima Souza"))
                // A versao avanca a cada gravacao.
                .andExpect(jsonPath("$.versao").value(1));
    }

    /**
     * O cenario do relatorio: A e B leem a versao 1, A salva, B tenta salvar
     * a partir da versao velha.
     */
    @Test
    void edicaoSobreVersaoAntigaEhRecusadaSemPerderDado() throws Exception {
        var cliente = criarEObter("Carla Dias");
        String id = cliente.get("id").asText();
        long versaoLidaPorAmbos = cliente.get("versao").asLong();

        // A salva primeiro.
        atualizar(id, "Carla Dias — editado por A", versaoLidaPorAmbos)
                .andExpect(status().isOk());

        // B parte da versao que leu e e recusado.
        atualizar(id, "Carla Dias — editado por B", versaoLidaPorAmbos)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("REGRA_DE_NEGOCIO_VIOLADA"));

        // O dado de A continua no banco: nada foi sobrescrito.
        mockMvc.perform(get("/api/clientes/" + id).header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.nome").value("Carla Dias — editado por A"));
    }

    @Test
    void depoisDeRecarregarAEdicaoDeBFunciona() throws Exception {
        var cliente = criarEObter("Diego Reis");
        String id = cliente.get("id").asText();
        long versaoInicial = cliente.get("versao").asLong();

        atualizar(id, "Diego Reis — A", versaoInicial).andExpect(status().isOk());
        atualizar(id, "Diego Reis — B", versaoInicial).andExpect(status().isConflict());

        // B recarrega e refaz: e o caminho de recuperacao que a interface segue.
        MvcResult atual = mockMvc.perform(get("/api/clientes/" + id)
                        .header("Authorization", "Bearer " + token))
                .andReturn();
        long versaoAtual = objectMapper.readTree(atual.getResponse().getContentAsString())
                .get("versao").asLong();

        atualizar(id, "Diego Reis — B", versaoAtual)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nome").value("Diego Reis — B"));
    }

    @Test
    void edicaoSemVersaoEhRecusada() throws Exception {
        var cliente = criarEObter("Elisa Prado");

        mockMvc.perform(put("/api/clientes/" + cliente.get("id").asText())
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("nome", "Elisa", "tipoAtendimento", "AVULSO"))))
                .andExpect(status().isBadRequest());
    }

    /** Duas gravacoes de fato simultaneas: exatamente uma pode vencer. */
    @Test
    void duasGravacoesSimultaneasSoUmaVence() throws Exception {
        var cliente = criarEObter("Fabio Nunes");
        String id = cliente.get("id").asText();
        long versao = cliente.get("versao").asLong();

        var pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            var chamadas = java.util.List.<java.util.concurrent.Callable<Integer>>of(
                    () -> atualizar(id, "Fabio — A", versao).andReturn().getResponse().getStatus(),
                    () -> atualizar(id, "Fabio — B", versao).andReturn().getResponse().getStatus());

            long sucessos = pool.invokeAll(chamadas).stream()
                    .map(f -> {
                        try {
                            return f.get();
                        } catch (Exception e) {
                            return 500;
                        }
                    })
                    .filter(s -> s == 200)
                    .count();

            assertEquals(1, sucessos,
                    "Duas gravacoes concorrentes sobre a mesma versao nao podem vencer as duas.");
        } finally {
            pool.shutdownNow();
        }
    }

    private org.springframework.test.web.servlet.ResultActions atualizar(
            String id, String nome, long versao) throws Exception {
        return mockMvc.perform(put("/api/clientes/" + id)
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                        "nome", nome, "tipoAtendimento", "AVULSO", "versao", versao))));
    }

    private org.springframework.test.web.servlet.ResultActions criarCliente(String nome)
            throws Exception {
        return mockMvc.perform(post("/api/clientes")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("nome", nome))))
                .andExpect(status().isCreated());
    }

    private tools.jackson.databind.JsonNode criarEObter(String nome) throws Exception {
        MvcResult r = criarCliente(nome).andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString());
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
