package com.terapia.api.auth;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class IpDoClienteTest {

    private static MockHttpServletRequest requisicao(String remoteAddr, String xForwardedFor) {
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setRemoteAddr(remoteAddr);
        if (xForwardedFor != null) {
            req.addHeader("X-Forwarded-For", xForwardedFor);
        }
        return req;
    }

    @Test
    void semProxyOHeaderEhIgnorado() {
        IpDoCliente ip = new IpDoCliente(0);

        assertThat(ip.de(requisicao("198.51.100.7", "1.2.3.4"))).isEqualTo("198.51.100.7");
    }

    @Test
    void comUmProxyValeAUltimaEntrada() {
        IpDoCliente ip = new IpDoCliente(1);

        assertThat(ip.de(requisicao("10.0.0.1", "203.0.113.10"))).isEqualTo("203.0.113.10");
    }

    @Test
    void valorForjadoPeloClienteAEsquerdaEhIgnorado() {
        IpDoCliente ip = new IpDoCliente(1);

        // O cliente mandou "1.2.3.4, 5.6.7.8"; o proxy acrescentou quem viu.
        assertThat(ip.de(requisicao("10.0.0.1", "1.2.3.4, 5.6.7.8, 203.0.113.10")))
                .isEqualTo("203.0.113.10");
    }

    @Test
    void comDoisProxiesValeAPenultimaEntrada() {
        IpDoCliente ip = new IpDoCliente(2);

        assertThat(ip.de(requisicao("10.0.0.1", "1.2.3.4, 203.0.113.10, 172.16.0.5")))
                .isEqualTo("203.0.113.10");
    }

    @Test
    void semHeaderValeAConexao() {
        IpDoCliente ip = new IpDoCliente(1);

        assertThat(ip.de(requisicao("10.0.0.1", null))).isEqualTo("10.0.0.1");
        assertThat(ip.de(requisicao("10.0.0.1", "  "))).isEqualTo("10.0.0.1");
    }

    @Test
    void headerMaisCurtoQueACadeiaDeclaradaValeAConexao() {
        IpDoCliente ip = new IpDoCliente(2);

        assertThat(ip.de(requisicao("10.0.0.1", "203.0.113.10"))).isEqualTo("10.0.0.1");
    }

    @Test
    void entradaVaziaNaoViraChave() {
        IpDoCliente ip = new IpDoCliente(1);

        assertThat(ip.de(requisicao("10.0.0.1", "1.2.3.4, "))).isEqualTo("10.0.0.1");
    }

    @Test
    void quantidadeNegativaEhRecusada() {
        assertThatThrownBy(() -> new IpDoCliente(-1)).isInstanceOf(IllegalArgumentException.class);
    }
}
