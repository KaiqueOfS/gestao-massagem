package com.terapia.api.config;

import com.terapia.api.support.CenarioBase;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.TimeZone;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * "Hoje" e "agora" sao do fuso da terapeuta, nao do servidor.
 *
 * O caso que estes testes fecham: em producao (Render) a JVM roda em UTC, 3h a
 * frente de Sao Paulo. Sem fuso de negocio fixo, um horario daqui a 1h era
 * recusado como "no passado" e o "hoje" do dashboard virava o dia seguinte
 * depois das 21h. Na maquina de desenvolvimento (-03:00) nada disso aparecia.
 *
 * Para provar a correcao em outro fuso, rode a suite com a JVM em UTC:
 *   ./mvnw test -Dtest=FusoHorarioIntegrationTest -DargLine=-Duser.timezone=UTC
 */
class FusoHorarioIntegrationTest extends CenarioBase {

    private static final ZoneId SAO_PAULO = ZoneId.of("America/Sao_Paulo");

    @BeforeEach
    void setUp() throws Exception {
        prepararCenario();
    }

    @Test
    void aJvmUsaOFusoDeNegocio() {
        assertThat(TimeZone.getDefault().getID()).isEqualTo("America/Sao_Paulo");
    }

    @Test
    void horarioDaquiAPoucoNoFusoDaTerapeutaEhAceito() throws Exception {
        LocalDateTime daquiAPouco = LocalDateTime.now(SAO_PAULO)
                .plusMinutes(90).truncatedTo(ChronoUnit.MINUTES);

        criarAgendamento(daquiAPouco.toLocalDate(), daquiAPouco.toLocalTime(), 60);
    }

    /**
     * O "ja comecou" de concluir e medido no relogio de Sao Paulo: uma sessao
     * daqui a 3h em Sao Paulo ainda nao comecou, mesmo que a JVM estivesse em
     * UTC (3h a frente) e achasse que ja passou.
     */
    @Test
    void concluirUsaOAgoraDeSaoPaulo() throws Exception {
        LocalDateTime agora = LocalDateTime.now(SAO_PAULO).truncatedTo(ChronoUnit.MINUTES);
        org.junit.jupiter.api.Assumptions.assumeTrue(
                agora.toLocalTime().isBefore(java.time.LocalTime.of(20, 30)));

        LocalDateTime daquiATresHoras = agora.plusHours(3);
        String id = criarAgendamento(daquiATresHoras.toLocalDate(), daquiATresHoras.toLocalTime(), 30);

        mockMvc.perform(patch("/api/agendamentos/" + id + "/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CONCLUIDO\"}"))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void hojeDoDashboardEhODiaEmSaoPaulo() throws Exception {
        mockMvc.perform(get("/api/dashboard").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hoje").value(LocalDate.now(SAO_PAULO).toString()));
    }
}
