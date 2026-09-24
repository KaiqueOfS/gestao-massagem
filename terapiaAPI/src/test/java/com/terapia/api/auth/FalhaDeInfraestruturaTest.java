package com.terapia.api.auth;

import com.terapia.api.support.IntegrationTestBase;
import com.terapia.api.usuario.Usuario;
import com.terapia.api.usuario.UsuarioRepository;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.ObjectMapper;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Falha de infraestrutura nao pode ser confundida com falha de credencial.
 *
 * O caso que estes testes fecham: com o Postgres fora do ar, o filtro de
 * autenticacao nao conseguia conferir o usuario e a requisicao terminava em
 * 401. O frontend le 401 como "sessao expirou", limpa o armazenamento e manda
 * a terapeuta para a tela de login — no meio de um incidente, dizendo a ela
 * que o problema era a conta dela.
 *
 * A diferenca que precisa existir:
 *   token ausente / invalido / expirado  → 401
 *   banco indisponivel                   → 503, sessao preservada
 */
class FalhaDeInfraestruturaTest extends IntegrationTestBase {

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired PasswordEncoder passwordEncoder;

    @MockitoSpyBean UsuarioRepository usuarioRepository;

    private static final String EMAIL = "terapeuta@teste.com";
    private static final String SENHA = "senhaSegura123";

    @BeforeEach
    void setUp() {
        usuarioRepository.save(new Usuario("Terapeuta Teste", EMAIL, passwordEncoder.encode(SENHA)));
    }

    // ---------------------------------------------------------------- 401

    @Test
    void semAutenticacaoContinua401() throws Exception {
        mockMvc.perform(get("/api/clientes"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("NAO_AUTENTICADO"));
    }

    @Test
    void tokenInvalidoContinua401() throws Exception {
        mockMvc.perform(get("/api/clientes").header("Authorization", "Bearer nao-e-um-jwt"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void tokenAdulteradoContinua401() throws Exception {
        String token = login();
        // Altera o PRIMEIRO caractere da assinatura, nao o ultimo. A assinatura
        // HS256 tem 32 bytes = 43 caracteres base64url, e os 2 bits baixos do
        // ultimo caractere sao descartados na decodificacao: trocar um "B" final
        // por "A" gerava os mesmos bytes, a assinatura continuava valida e o
        // teste falhava em ~5% das execucoes.
        int inicioAssinatura = token.lastIndexOf('.') + 1;
        char original = token.charAt(inicioAssinatura);
        String adulterado = token.substring(0, inicioAssinatura)
                + (original == 'A' ? 'B' : 'A')
                + token.substring(inicioAssinatura + 1);

        mockMvc.perform(get("/api/clientes").header("Authorization", "Bearer " + adulterado))
                .andExpect(status().isUnauthorized());
    }

    // ---------------------------------------------------------------- 503

    @Test
    void bancoIndisponivelDevolve503ENaoDerrubaASessao() throws Exception {
        String token = login();

        // A partir daqui o banco "caiu" para as consultas de autenticacao.
        doThrow(new DataAccessResourceFailureException("banco fora do ar"))
                .when(usuarioRepository).findByEmail(anyString());

        MvcResult r = mockMvc.perform(get("/api/clientes")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").value("SERVICO_INDISPONIVEL"))
                .andReturn();

        String corpo = r.getResponse().getContentAsString();
        assertFalse(corpo.contains("Exception"), "A resposta nao pode vazar excecao.");
        assertFalse(corpo.contains("DataAccess"), "A resposta nao pode vazar a classe interna.");
        assertFalse(corpo.toLowerCase().contains("jdbc"), "A resposta nao pode vazar detalhe do banco.");
    }

    /**
     * O ponto que importa para a terapeuta: quando o banco volta, o MESMO
     * token continua funcionando. A sessao nao foi invalidada pela queda.
     */
    @Test
    void depoisQueOBancoVoltaOMesmoTokenFunciona() throws Exception {
        String token = login();

        doThrow(new DataAccessResourceFailureException("banco fora do ar"))
                .when(usuarioRepository).findByEmail(anyString());

        mockMvc.perform(get("/api/clientes").header("Authorization", "Bearer " + token))
                .andExpect(status().isServiceUnavailable());

        // Banco volta.
        doReturn(usuarioRepository.findAll().stream()
                .filter(u -> u.getEmail().equals(EMAIL)).findFirst())
                .when(usuarioRepository).findByEmail(EMAIL);

        mockMvc.perform(get("/api/clientes").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
    }

    private String login() throws Exception {
        MvcResult r = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("email", EMAIL, "senha", SENHA))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString())
                .get("accessToken").asText();
    }
}
