package com.terapia.api.ia;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * O diagnostico de inicializacao precisa apontar a configuracao que deixa a
 * IA desligada em silencio — e nunca imprimir a chave.
 */
class DiagnosticoDaIaTest {

    private static final String CHAVE = "gsk_valor_que_nao_pode_aparecer";

    @Test
    void chaveDoGroqSemIaProvedorGroqEAvisadaExplicitamente() {
        DiagnosticoDaIa d = new DiagnosticoDaIa(provedor(false), "anthropic", "", CHAVE);

        List<DiagnosticoDaIa.Mensagem> m = d.mensagens();

        assertThat(m).anyMatch(x -> x.alerta() && x.texto().contains("IA_PROVEDOR=groq"));
        assertThat(m).allMatch(x -> !x.texto().contains(CHAVE));
    }

    @Test
    void groqSelecionadoSemChaveAvisaModoManual() {
        DiagnosticoDaIa d = new DiagnosticoDaIa(provedor(false), "groq", "", "");

        assertThat(d.mensagens()).singleElement()
                .satisfies(x -> {
                    assertThat(x.alerta()).isTrue();
                    assertThat(x.texto()).contains("provedor=groq").contains("SEM credencial");
                });
    }

    @Test
    void chaveAnthropicComProvedorGroqSemChaveEAvisada() {
        DiagnosticoDaIa d = new DiagnosticoDaIa(provedor(false), "groq", CHAVE, "");

        assertThat(d.mensagens()).anyMatch(x -> x.alerta() && x.texto().contains("GROQ_API_KEY esta vazia"));
        assertThat(d.mensagens()).allMatch(x -> !x.texto().contains(CHAVE));
    }

    @Test
    void configuracaoCorretaSoInformaSemAlerta() {
        DiagnosticoDaIa d = new DiagnosticoDaIa(provedor(true), "groq", "", CHAVE);

        assertThat(d.mensagens()).singleElement()
                .satisfies(x -> {
                    assertThat(x.alerta()).isFalse();
                    assertThat(x.texto()).contains("provedor=groq", "modelo=modelo-teste", "credencial presente");
                    assertThat(x.texto()).doesNotContain(CHAVE);
                });
    }

    private static IAProvider provedor(boolean configurado) {
        return new IAProvider() {
            @Override
            public boolean configurado() {
                return configurado;
            }

            @Override
            public String getModelo() {
                return "modelo-teste";
            }

            @Override
            public boolean degradado() {
                return false;
            }

            @Override
            public String completar(String instrucaoSistema, String prompt, int tetoDeTokens) {
                throw new UnsupportedOperationException();
            }
        };
    }
}
