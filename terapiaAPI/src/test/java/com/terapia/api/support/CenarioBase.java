package com.terapia.api.support;

import com.terapia.api.agendamentos.AgendamentoRepository;
import com.terapia.api.auth.entity.RefreshTokenRepository;
import com.terapia.api.clientes.Cliente;
import com.terapia.api.clientes.ClienteRepository;
import com.terapia.api.clientes.TipoAtendimento;
import com.terapia.api.usuario.Usuario;
import com.terapia.api.usuario.UsuarioRepository;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.ObjectMapper;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Montagem comum aos testes dos modulos que dependem de sessao concluida
 * (prontuario, faturamento, dashboard): usuaria autenticada, um cliente e
 * helpers para criar e concluir agendamentos.
 */
public abstract class CenarioBase extends IntegrationTestBase {

    protected static final String EMAIL = "terapeuta@teste.com";
    protected static final String SENHA = "senhaSegura123";

    @Autowired protected MockMvc mockMvc;
    @Autowired protected ObjectMapper objectMapper;
    @Autowired protected AgendamentoRepository agendamentoRepository;
    @Autowired protected ClienteRepository clienteRepository;
    @Autowired protected UsuarioRepository usuarioRepository;
    @Autowired protected RefreshTokenRepository refreshTokenRepository;
    @Autowired protected PasswordEncoder passwordEncoder;

    protected String token;
    protected UUID clienteId;

    protected void prepararCenario() throws Exception {
        usuarioRepository.save(new Usuario("Terapeuta Teste", EMAIL, passwordEncoder.encode(SENHA)));
        token = login();
        clienteId = clienteRepository.save(new Cliente("Cliente Teste", null, null, null, null,
                null, null, null, null, null, TipoAtendimento.AVULSO)).getId();
    }

    protected String login() throws Exception {
        String body = objectMapper.writeValueAsString(Map.of("email", EMAIL, "senha", SENHA));
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andReturn();
        return json(result).get("accessToken").asText();
    }

    protected String criarAgendamento(LocalDate data, LocalTime hora, int duracao) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("clienteId", clienteId.toString());
        body.put("data", data.toString());
        body.put("hora", hora.toString());
        body.put("duracao", duracao);
        body.put("tipoTerapia", "Liberacao Miofascial");

        MvcResult result = mockMvc.perform(post("/api/agendamentos")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated()).andReturn();
        return json(result).get("id").asText();
    }

    /** Agendamento ja concluido: pre-condicao de prontuario e de lancamento. */
    protected String criarAgendamentoConcluido(LocalDate data, LocalTime hora) throws Exception {
        String id = criarAgendamento(data, hora, 60);
        concluir(id);
        return id;
    }

    protected void concluir(String agendamentoId) throws Exception {
        mockMvc.perform(patch("/api/agendamentos/" + agendamentoId + "/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CONCLUIDO\"}"))
                .andExpect(status().isOk());
    }

    protected tools.jackson.databind.JsonNode json(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }
}
