package com.terapia.api.demo;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalTime;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

class DemoUnitTest {

    // --- horario das sessoes de hoje -------------------------------------------

    @Test
    void primeiroHorarioDeHojeFicaUmaHoraAFrenteEmMeiaHoraCheia() {
        assertThat(DemoSeeder.primeiroHorarioDeHoje(LocalTime.of(10, 0))).isEqualTo(LocalTime.of(11, 0));
        assertThat(DemoSeeder.primeiroHorarioDeHoje(LocalTime.of(10, 1))).isEqualTo(LocalTime.of(11, 30));
        assertThat(DemoSeeder.primeiroHorarioDeHoje(LocalTime.of(10, 31))).isEqualTo(LocalTime.of(12, 0));
    }

    @Test
    void primeiroHorarioDeHojeNuncaSaiDoExpediente() {
        assertThat(DemoSeeder.primeiroHorarioDeHoje(LocalTime.of(0, 5))).isEqualTo(LocalTime.of(7, 0));
        assertThat(DemoSeeder.primeiroHorarioDeHoje(LocalTime.of(23, 59))).isEqualTo(LocalTime.of(20, 0));
    }

    /** A segunda sessao (90 min depois, 60 de duracao) nao se sobrepoe e nao passa da meia-noite. */
    @Test
    void asDuasSessoesDeHojeNuncaSeSobrepoemNemAtravessamAMeiaNoite() {
        for (int minuto = 0; minuto < 24 * 60; minuto++) {
            LocalTime primeira = DemoSeeder.primeiroHorarioDeHoje(LocalTime.of(minuto / 60, minuto % 60));
            LocalTime segunda = primeira.plusMinutes(90);

            assertThat(segunda).as("minuto %d", minuto).isAfter(primeira);
            int fimDaSegunda = segunda.getHour() * 60 + segunda.getMinute() + 60;
            assertThat(fimDaSegunda).as("minuto %d", minuto).isLessThanOrEqualTo(24 * 60);
            // Fim da primeira (60 min) antes do inicio da segunda.
            assertThat(primeira.plusMinutes(60)).as("minuto %d", minuto).isBeforeOrEqualTo(segunda);
        }
    }

    // --- quais pedidos a cadeia do frontend cobre --------------------------------

    private static boolean cobre(String metodo, String caminho) {
        MockHttpServletRequest request = new MockHttpServletRequest(metodo, caminho);
        return DemoWebConfig.ehLeituraDeArquivoDoFrontend(request);
    }

    @Test
    void aCadeiaDoFrontendCobreSoLeituraForaDeApi() {
        assertThat(cobre("GET", "/")).isTrue();
        assertThat(cobre("GET", "/index.html")).isTrue();
        assertThat(cobre("GET", "/assets/app.js")).isTrue();
        assertThat(cobre("GET", "/clientes/123")).isTrue();
        assertThat(cobre("HEAD", "/agenda")).isTrue();
    }

    @Test
    void aCadeiaDoFrontendNuncaCobreApiNemEscrita() {
        assertThat(cobre("GET", "/api")).isFalse();
        assertThat(cobre("GET", "/api/clientes")).isFalse();
        assertThat(cobre("GET", "/api/auth/login")).isFalse();
        assertThat(cobre("POST", "/agenda")).isFalse();
        assertThat(cobre("PUT", "/index.html")).isFalse();
        assertThat(cobre("DELETE", "/assets/app.js")).isFalse();
    }
}
