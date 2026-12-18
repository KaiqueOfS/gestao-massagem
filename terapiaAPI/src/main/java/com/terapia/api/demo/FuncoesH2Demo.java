package com.terapia.api.demo;

/**
 * Funcoes do Postgres que o H2 nao tem, registradas como ALIAS na URL do banco
 * do perfil demo (application-demo.yml).
 *
 * Precisa ser uma classe compilada, e nao codigo inline no ALIAS: o H2 compila
 * codigo inline com o compilador do JDK, que a imagem final (so JRE) nao tem.
 */
public final class FuncoesH2Demo {

    private FuncoesH2Demo() {
    }

    /**
     * Substitui pg_advisory_xact_lock, usada em AgendamentoRepository.travarAgenda
     * para serializar escritas da agenda no Postgres. Aqui nao trava nada: a demo
     * roda um unico processo com dados descartaveis, e a checagem de sobreposicao
     * do AgendamentoService continua valendo. Perde-se so a protecao contra duas
     * escritas exatamente simultaneas, que no Postgres e fechada pelo lock e pela
     * restricao de exclusao da V15.
     */
    public static int pgAdvisoryXactLock(long chave) {
        return 0;
    }
}
