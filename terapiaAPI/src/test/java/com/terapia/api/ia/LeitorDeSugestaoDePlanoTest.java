package com.terapia.api.ia;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Leitura da resposta da IA.
 *
 * Modelo de linguagem nao e contrato: ele envolve o JSON em markdown, escreve
 * uma frase antes, troca lista por string, omite campo. Estes casos fixam o
 * que o sistema aceita e o que ele recusa — e garantem que uma resposta
 * estranha nunca vira campo vazio silencioso no plano da terapeuta.
 */
class LeitorDeSugestaoDePlanoTest {

    private final LeitorDeSugestaoDePlano leitor = new LeitorDeSugestaoDePlano(JsonMapper.builder().build());

    private static final String COMPLETA = """
            {
              "frequencia": "1 a 2 sessoes por semana",
              "terapia": {
                "modalidade": "Liberacao miofascial",
                "objetivo": "Reduzir tensao cervical e recuperar amplitude",
                "tecnicas": ["Liberacao miofascial", "Dry Needling", "Ventosaterapia"],
                "regioes": ["Trapezio superior", "Cervical"],
                "duracaoSugerida": "Reavaliar apos 4 sessoes",
                "justificativa": "Dor 7 de 10 com tensao cervical relatada ha semanas",
                "pontosDeAtencao": ["Confirmar ausencia de contraindicacao a agulhamento"],
                "alternativas": ["Termoterapia associada"]
              },
              "metas": ["Reduzir a dor para 3 de 10", "Recuperar rotacao cervical"]
            }
            """;

    @Test
    void leJsonCompleto() {
        var s = leitor.ler(COMPLETA, "claude-sonnet-5");

        assertThat(s.frequencia()).isEqualTo("1 a 2 sessoes por semana");
        assertThat(s.terapia().modalidade()).isEqualTo("Liberacao miofascial");
        assertThat(s.terapia().tecnicas()).containsExactly(
                "Liberacao miofascial", "Dry Needling", "Ventosaterapia");
        assertThat(s.terapia().regioes()).containsExactly("Trapezio superior", "Cervical");
        assertThat(s.terapia().justificativa()).contains("Dor 7 de 10");
        assertThat(s.metas()).hasSize(2);
        assertThat(s.modelo()).isEqualTo("claude-sonnet-5");
        assertThat(s.aviso()).contains("revise");
    }

    @Test
    void aceitaJsonDentroDeCercaMarkdown() {
        String comCerca = "Claro! Segue a sugestao:\n```json\n" + COMPLETA + "\n```\nEspero ter ajudado.";

        var s = leitor.ler(comCerca, "m");

        assertThat(s.frequencia()).isEqualTo("1 a 2 sessoes por semana");
        assertThat(s.metas()).hasSize(2);
    }

    @Test
    void aceitaListaEnviadaComoTextoDeLinhas() {
        String texto = """
                {
                  "frequencia": "Semanal",
                  "terapia": { "modalidade": "Massagem" },
                  "metas": "- Reduzir dor\\n- Melhorar sono\\n- Voltar a caminhar"
                }
                """;

        var s = leitor.ler(texto, "m");

        // Marcadores de lista sao removidos; cada linha vira uma meta.
        assertThat(s.metas()).containsExactly("Reduzir dor", "Melhorar sono", "Voltar a caminhar");
    }

    @Test
    void camposAusentesViramNuloOuListaVazia() {
        var s = leitor.ler("{\"frequencia\": \"Quinzenal\"}", "m");

        assertThat(s.frequencia()).isEqualTo("Quinzenal");
        assertThat(s.terapia().modalidade()).isNull();
        assertThat(s.terapia().tecnicas()).isEmpty();
        assertThat(s.metas()).isEmpty();
    }

    @Test
    void campoEmBrancoNaoViraStringVazia() {
        var s = leitor.ler("{\"frequencia\": \"   \", \"terapia\": {\"modalidade\": \"Massagem\"}}", "m");

        assertThat(s.frequencia()).isNull();
        assertThat(s.terapia().modalidade()).isEqualTo("Massagem");
    }

    @Test
    void limitaOTamanhoDasListas() {
        StringBuilder muitas = new StringBuilder("{\"terapia\":{\"tecnicas\":[");
        for (int i = 0; i < 30; i++) {
            muitas.append(i > 0 ? "," : "").append("\"tecnica ").append(i).append("\"");
        }
        muitas.append("]}}");

        var s = leitor.ler(muitas.toString(), "m");

        assertThat(s.terapia().tecnicas()).hasSize(8);
    }

    // -- recusas --------------------------------------------------------------

    @Test
    void respostaSemJsonVira503ComMensagemAcionavel() {
        assertThatThrownBy(() -> leitor.ler("Desculpe, nao consigo ajudar com isso.", "m"))
                .isInstanceOf(IaIndisponivelException.class)
                .hasMessageContaining("formato inesperado")
                .hasMessageContaining("manualmente");
    }

    @Test
    void jsonMalformadoVira503() {
        assertThatThrownBy(() -> leitor.ler("{\"frequencia\": \"Semanal\", }{", "m"))
                .isInstanceOf(IaIndisponivelException.class);
    }

    @Test
    void jsonValidoPoremVazioVira503() {
        // Estrutura correta e nenhum conteudo: mostrar isso na tela seria pior
        // que avisar que nao deu certo.
        assertThatThrownBy(() -> leitor.ler("{\"terapia\": {}, \"metas\": []}", "m"))
                .isInstanceOf(IaIndisponivelException.class)
                .hasMessageContaining("sem conteudo aproveitavel");
    }

    @Test
    void respostaNulaVira503() {
        assertThatThrownBy(() -> leitor.ler(null, "m"))
                .isInstanceOf(IaIndisponivelException.class);
    }
}
