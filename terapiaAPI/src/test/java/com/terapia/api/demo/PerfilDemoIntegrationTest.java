package com.terapia.api.demo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.terapia.api.agendamentos.AgendamentoRepository;
import com.terapia.api.clientes.ClienteRepository;
import com.terapia.api.usuario.UsuarioBootstrapRunner;
import com.terapia.api.usuario.UsuarioRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Sobe a aplicacao inteira com o perfil demo, em H2 em memoria: nao precisa de
 * Docker nem de Postgres, ao contrario do restante da suite de integracao.
 *
 * Os valores de JWT_SECRET e DEMO_PASSWORD abaixo sao so deste teste. Entram como
 * propriedades do ambiente de teste, o mesmo caminho das variaveis de ambiente
 * em producao: o codigo nao os conhece.
 */
@SpringBootTest(properties = {
        "JWT_SECRET=segredo-so-do-teste-da-demo-0123456789-abcdef",
        "DEMO_PASSWORD=senha-so-do-teste-demo"
})
@AutoConfigureMockMvc
@ActiveProfiles("demo")
class PerfilDemoIntegrationTest {

    private static final String EMAIL_DEMO = "demo@example.com";
    private static final String SENHA_DEMO = "senha-so-do-teste-demo";

    /** Palavras que indicariam rota de conta: cadastro, troca de nome, de senha ou de perfil. */
    private static final Pattern ROTA_DE_CONTA = Pattern.compile(
            "regist|cadastr|signup|sign-up|senha|password|perfil|profile|usuario|conta|account");

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private ApplicationContext contexto;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private ClienteRepository clienteRepository;
    @Autowired private AgendamentoRepository agendamentoRepository;
    @Autowired private RequestMappingHandlerMapping mapeamentos;

    // --- conta demo ----------------------------------------------------------

    @Test
    void contaDemoEntraComASenhaDoAmbiente() throws Exception {
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(corpoDeLogin(EMAIL_DEMO, SENHA_DEMO)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty());
    }

    @Test
    void senhaErradaNaoEntra() throws Exception {
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(corpoDeLogin(EMAIL_DEMO, "outra-senha-qualquer")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void existeSoUmaConta_ABootstrapNaoSobeNaDemo() {
        assertThat(usuarioRepository.count()).isEqualTo(1);
        assertThat(contexto.getBeanNamesForType(UsuarioBootstrapRunner.class)).isEmpty();
    }

    // --- cadastro e troca de nome/senha --------------------------------------

    @Test
    void naoExisteRotaDeCadastroNemDeTrocaDeNomeOuSenha() {
        List<String> rotas = mapeamentos.getHandlerMethods().keySet().stream()
                .flatMap(info -> padroes(info).stream())
                .toList();

        assertThat(rotas).isNotEmpty();
        assertThat(rotas)
                .as("Rota de conta na demo: a conta e compartilhada por todos os visitantes. "
                        + "Se criar uma rota de cadastro, troca de nome ou de senha, bloqueie-a "
                        + "no perfil demo (Environment.acceptsProfiles(Profiles.of(\"demo\"))) "
                        + "e ajuste este teste.")
                .noneMatch(rota -> ROTA_DE_CONTA.matcher(rota.toLowerCase()).find());
        assertThat(rotas.stream().filter(r -> r.startsWith("/api/auth")))
                .containsExactlyInAnyOrder("/api/auth/login", "/api/auth/refresh", "/api/auth/logout");
    }

    @Test
    void tentativaDeCadastroOuTrocaDeSenhaNaoFunciona() throws Exception {
        String token = token();
        String corpo = "{\"nome\":\"Intruso\",\"email\":\"intruso@example.com\",\"senha\":\"qualquer-senha-1\"}";

        for (String caminho : List.of("/api/auth/register", "/api/auth/cadastro", "/api/usuarios",
                "/api/usuario/senha", "/api/perfil")) {
            MvcResult resultado = mockMvc.perform(post(caminho)
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON).content(corpo))
                    .andReturn();
            assertThat(resultado.getResponse().getStatus())
                    .as("POST %s", caminho).isBetween(400, 499);
        }
        assertThat(usuarioRepository.count()).isEqualTo(1);
    }

    // --- dados de exemplo ----------------------------------------------------

    @Test
    void osDadosDeExemploSaoFicticios() throws Exception {
        String token = token();

        mockMvc.perform(get("/api/clientes").header("Authorization", "Bearer " + token)
                        .param("ativo", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(7)))
                .andExpect(jsonPath("$[*].nome", hasItems("Ana Exemplo", "Bruno Teste")));

        assertThat(clienteRepository.count()).isEqualTo(8);
        clienteRepository.findAll().forEach(cliente -> {
            assertThat(cliente.getEmail()).endsWith("@example.com");
            assertThat(cliente.getTelefone()).startsWith("(11) 90000-");
            assertThat(cliente.getObservacoes()).startsWith("[Dado fictício]");
        });
        assertThat(usuarioRepository.findByEmail(EMAIL_DEMO)).isPresent();
    }

    @Test
    void agendaEFaturamentoTemDadosEOsServicosDoBancoFuncionam() throws Exception {
        String token = token();
        LocalDate hoje = LocalDate.now();

        MvcResult agenda = mockMvc.perform(get("/api/agendamentos")
                        .header("Authorization", "Bearer " + token)
                        .param("inicio", hoje.minusDays(60).toString())
                        .param("fim", hoje.plusDays(60).toString()))
                .andExpect(status().isOk())
                .andReturn();
        List<String> status = objectMapper.readTree(agenda.getResponse().getContentAsString())
                .valueStream().map(n -> n.get("status").asText()).toList();
        assertThat(status).contains("AGENDADO", "CONCLUIDO", "CANCELADO");
        assertThat(agendamentoRepository.count()).isEqualTo(19);

        mockMvc.perform(get("/api/dashboard").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/lancamentos").header("Authorization", "Bearer " + token)
                        .param("inicio", hoje.minusDays(60).toString())
                        .param("fim", hoje.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(10)));
        mockMvc.perform(get("/api/pacotes").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)));
    }

    @Test
    void agendarFuncionaNoH2EAChecagemDeConflitoSeguraValendo() throws Exception {
        String token = token();
        String clienteId = objectMapper.readTree(
                        mockMvc.perform(get("/api/clientes").header("Authorization", "Bearer " + token)
                                        .param("nome", "Ana"))
                                .andReturn().getResponse().getContentAsString())
                .get(0).get("id").asText();
        String sessao = objectMapper.writeValueAsString(Map.of(
                "clienteId", clienteId,
                "data", LocalDate.now().plusDays(40).toString(),
                "hora", "10:00",
                "duracao", 60,
                "tipoTerapia", "Massagem Relaxante"));

        // Passa pelo travarAgenda (pg_advisory_xact_lock), que no H2 e o substituto.
        MvcResult criada = mockMvc.perform(post("/api/agendamentos")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(sessao))
                .andExpect(status().isCreated())
                .andReturn();
        String idCriada = objectMapper.readTree(criada.getResponse().getContentAsString())
                .get("id").asText();
        try {
            mockMvc.perform(post("/api/agendamentos").header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON).content(sessao))
                    .andExpect(status().isConflict());
        } finally {
            // O contexto e compartilhado entre os testes: devolve a agenda ao estado do seed.
            mockMvc.perform(delete("/api/agendamentos/" + idCriada)
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isNoContent());
        }
    }

    @Test
    void iaFicaDesligadaNaDemo() throws Exception {
        mockMvc.perform(get("/api/ia/status").header("Authorization", "Bearer " + token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.disponivel").value(false));
    }

    // --- frontend servido pelo jar ---------------------------------------------

    @Test
    void rotasDoFrontendRespondemSemTokenEDevolvemOIndex() throws Exception {
        for (String rota : List.of("/login", "/agenda", "/clientes", "/clientes/123")) {
            mockMvc.perform(get(rota)).andExpect(forwardedUrl("/index.html"));
        }
    }

    @Test
    void aApiContinuaProtegidaEErroDeApiNaoViraPaginaDoFrontend() throws Exception {
        mockMvc.perform(get("/api/clientes")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/rota-que-nao-existe")).andExpect(status().isUnauthorized());
        // Escrita fora de /api tambem nao ganha passe livre.
        mockMvc.perform(post("/agenda")).andExpect(status().isUnauthorized());

        MvcResult comToken = mockMvc.perform(get("/api/rota-que-nao-existe")
                        .header("Authorization", "Bearer " + token()))
                .andReturn();
        assertThat(comToken.getResponse().getForwardedUrl()).isNull();
        assertThat(comToken.getResponse().getStatus()).isBetween(400, 499);
    }

    // -------------------------------------------------------------------------

    private String token() throws Exception {
        MvcResult resultado = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corpoDeLogin(EMAIL_DEMO, SENHA_DEMO)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode json = objectMapper.readTree(resultado.getResponse().getContentAsString());
        return json.get("accessToken").asText();
    }

    private String corpoDeLogin(String email, String senha) throws Exception {
        return objectMapper.writeValueAsString(Map.of("email", email, "senha", senha));
    }

    private static List<String> padroes(RequestMappingInfo info) {
        if (info.getPathPatternsCondition() == null) {
            return List.of();
        }
        return info.getPathPatternsCondition().getPatterns().stream()
                .map(p -> p.getPatternString()).toList();
    }
}
