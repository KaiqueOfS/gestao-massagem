package com.terapia.api.clientes;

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
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Testes de integracao do modulo Clientes.
 *
 * Pre-requisito: docker compose up em /c/ProjetoCliente/terapiaAPI.
 */
class ClienteIntegrationTest extends com.terapia.api.support.IntegrationTestBase {

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired ClienteRepository clienteRepository;
    @Autowired UsuarioRepository usuarioRepository;
    @Autowired RefreshTokenRepository refreshTokenRepository;
    @Autowired PasswordEncoder passwordEncoder;

    private static final String EMAIL = "terapeuta@teste.com";
    private static final String SENHA = "senhaSegura123";

    private String token;

    @BeforeEach
    void setUp() throws Exception {
        usuarioRepository.save(new Usuario("Terapeuta Teste", EMAIL, passwordEncoder.encode(SENHA)));
        token = login();
    }

    private String login() throws Exception {
        String body = objectMapper.writeValueAsString(Map.of("email", EMAIL, "senha", SENHA));
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString())
                .get("accessToken").asText();
    }

    @Test
    void semTokenRetorna401() throws Exception {
        mockMvc.perform(get("/api/clientes"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void listarSemClientesRetornaListaVazia() throws Exception {
        mockMvc.perform(get("/api/clientes")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void cadastrarClienteMinimalRetorna201() throws Exception {
        String body = objectMapper.writeValueAsString(Map.of("nome", "Ana Souza"));

        mockMvc.perform(post("/api/clientes")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.nome").value("Ana Souza"))
                .andExpect(jsonPath("$.tipoAtendimento").value("AVULSO"));
    }

    @Test
    void cadastrarClienteCompletoRetorna201() throws Exception {
        String body = objectMapper.writeValueAsString(Map.of(
                "nome", "Carlos Lima",
                "tipoAtendimento", "PACOTE",
                "sexo", "MASCULINO",
                "telefone", "11999998888",
                "email", "carlos@email.com",
                "profissao", "Professor"
        ));

        mockMvc.perform(post("/api/clientes")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.nome").value("Carlos Lima"))
                .andExpect(jsonPath("$.tipoAtendimento").value("PACOTE"))
                .andExpect(jsonPath("$.sexo").value("MASCULINO"))
                .andExpect(jsonPath("$.telefone").value("11999998888"));
    }

    @Test
    void cadastrarSemNomeRetorna400() throws Exception {
        String body = objectMapper.writeValueAsString(Map.of("tipoAtendimento", "AVULSO"));

        mockMvc.perform(post("/api/clientes")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("DADOS_INVALIDOS"));
    }

    @Test
    void telefonesReaisSaoAceitos() throws Exception {
        for (String telefone : new String[] {
                "(11) 98888-1234", "11988881234", "+55 11 98888-1234", "(21) 3333-4444", "0800 123 4567", ""}) {
            mockMvc.perform(post("/api/clientes")
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of("nome", "Ana", "telefone", telefone))))
                    .andExpect(status().isCreated());
        }
    }

    @Test
    void telefoneInvalidoRetorna400() throws Exception {
        for (String telefone : new String[] {"abc", "123", "(11) 9999-xxxx", "1234567", "1234567890123456"}) {
            mockMvc.perform(post("/api/clientes")
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of("nome", "Ana", "telefone", telefone))))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.details[0]").value(org.hamcrest.Matchers.containsString("Telefone inválido")));
        }
    }

    @Test
    void nascimentoNoFuturoRetorna400ENoPassadoFunciona() throws Exception {
        mockMvc.perform(post("/api/clientes")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("nome", "Ana", "dataNascimento", "2999-01-01"))))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/clientes")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("nome", "Ana", "dataNascimento", "1940-05-17"))))
                .andExpect(status().isCreated());
    }

    @Test
    void nomesComAcentosEApostrofoContinuamValidos() throws Exception {
        mockMvc.perform(post("/api/clientes")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("nome", "Maria José D'Ávila-Nascimento"))))
                .andExpect(status().isCreated());
    }

    @Test
    void clientesHomonimosNaoSaoBloqueados() throws Exception {
        for (int i = 0; i < 2; i++) {
            mockMvc.perform(post("/api/clientes")
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of("nome", "Ana Souza"))))
                    .andExpect(status().isCreated());
        }
    }

    @Test
    void cadastrarComTipoAtendimentoInvalidoRetorna400() throws Exception {
        String body = "{\"nome\": \"Teste\", \"tipoAtendimento\": \"INVALIDO\"}";

        mockMvc.perform(post("/api/clientes")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("CORPO_INVALIDO"));
    }

    @Test
    void buscarPorIdExistenteRetorna200() throws Exception {
        String body = objectMapper.writeValueAsString(Map.of("nome", "Maria Pereira"));
        MvcResult create = mockMvc.perform(post("/api/clientes")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        String id = objectMapper.readTree(create.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(get("/api/clientes/" + id)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.nome").value("Maria Pereira"));
    }

    @Test
    void buscarPorIdInexistenteRetorna404() throws Exception {
        mockMvc.perform(get("/api/clientes/" + UUID.randomUUID())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("RECURSO_NAO_ENCONTRADO"));
    }

    @Test
    void buscarPorNomeFiltraCorretamente() throws Exception {
        for (String nome : new String[]{"Ana Paula", "Carlos Pereira", "Anabela Matos"}) {
            String body = objectMapper.writeValueAsString(Map.of("nome", nome));
            mockMvc.perform(post("/api/clientes")
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isCreated());
        }

        mockMvc.perform(get("/api/clientes?nome=ana")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].nome").value("Ana Paula"))
                .andExpect(jsonPath("$[1].nome").value("Anabela Matos"));
    }

    @Test
    void buscarPorNomeVazioRetornaTodos() throws Exception {
        for (String nome : new String[]{"Beatriz Silva", "Daniel Costa"}) {
            String body = objectMapper.writeValueAsString(Map.of("nome", nome));
            mockMvc.perform(post("/api/clientes")
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isCreated());
        }

        mockMvc.perform(get("/api/clientes?nome=")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void atualizarClienteRetorna200() throws Exception {
        String body = objectMapper.writeValueAsString(Map.of("nome", "Mariana Costa"));
        MvcResult create = mockMvc.perform(post("/api/clientes")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        var criado = objectMapper.readTree(create.getResponse().getContentAsString());
        String id = criado.get("id").asText();

        String updateBody = objectMapper.writeValueAsString(Map.of(
                "nome", "Mariana Costa Silva",
                "tipoAtendimento", "PACOTE",
                "telefone", "11988887777",
                "versao", criado.get("versao").asLong()
        ));
        mockMvc.perform(put("/api/clientes/" + id)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nome").value("Mariana Costa Silva"))
                .andExpect(jsonPath("$.tipoAtendimento").value("PACOTE"))
                .andExpect(jsonPath("$.telefone").value("11988887777"));
    }

    @Test
    void atualizarClienteInexistenteRetorna404() throws Exception {
        String body = objectMapper.writeValueAsString(
                Map.of("nome", "Qualquer", "tipoAtendimento", "AVULSO", "versao", 0));

        mockMvc.perform(put("/api/clientes/" + UUID.randomUUID())
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("RECURSO_NAO_ENCONTRADO"));
    }

    @Test
    void excluirClienteSemHistoricoRemoveDoBanco() throws Exception {
        String body = objectMapper.writeValueAsString(Map.of("nome", "Pedro Santos"));
        MvcResult create = mockMvc.perform(post("/api/clientes")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        String id = objectMapper.readTree(create.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(delete("/api/clientes/" + id)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resultado").value("EXCLUIDO"));

        mockMvc.perform(get("/api/clientes/" + id)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());
    }

    @Test
    void excluirClienteInexistenteRetorna404() throws Exception {
        mockMvc.perform(delete("/api/clientes/" + UUID.randomUUID())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("RECURSO_NAO_ENCONTRADO"));
    }
}
