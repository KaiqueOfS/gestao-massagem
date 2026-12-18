package com.terapia.api.config;

import java.nio.charset.StandardCharsets;

/**
 * Recusa subir o perfil demo em condicao insegura. Irma da ValidacaoDeProducao,
 * com as ameacas proprias da demonstracao publica.
 *
 * A mais grave: o perfil demo usa ddl-auto=create, que APAGA e recria as
 * tabelas. Variavel de ambiente vence arquivo de configuracao, entao um
 * SPRING_DATASOURCE_URL esquecido no ambiente faria a demo apontar para um
 * banco real e destruir os dados. Por isso a URL precisa ser H2 em memoria.
 *
 * Esta classe so valida. Quem a dispara, e quando, e a ValidacaoDeDemoConfig:
 * tem de ser ANTES de qualquer bean, ou o Hibernate poderia recriar o schema
 * do banco errado antes de a validacao agir.
 */
public class ValidacaoDeDemo {

    static final String PREFIXO_BANCO_EM_MEMORIA = "jdbc:h2:mem:";

    /** HS256 exige chave de pelo menos 256 bits (32 bytes). */
    static final int TAMANHO_MINIMO_DO_SEGREDO = 32;

    static final int TAMANHO_MINIMO_DA_SENHA = 8;

    private final String jwtSecret;
    private final String urlDoBanco;
    private final String senhaDemo;

    public ValidacaoDeDemo(String jwtSecret, String urlDoBanco, String senhaDemo) {
        this.jwtSecret = jwtSecret;
        this.urlDoBanco = urlDoBanco;
        this.senhaDemo = senhaDemo;
    }

    public void verificar() {
        exigir(urlDoBanco.startsWith(PREFIXO_BANCO_EM_MEMORIA),
                "o perfil demo recria o schema a cada subida e APAGA tabelas; so pode usar H2 em "
                + "memoria (jdbc:h2:mem:...). Remova SPRING_DATASOURCE_URL do ambiente.");

        exigir(!ValidacaoDeProducao.SECRET_DE_DESENVOLVIMENTO.equals(jwtSecret),
                "JWT_SECRET esta com o valor de desenvolvimento, que e publico no repositorio. "
                + "Defina um segredo proprio deste ambiente.");

        exigir(jwtSecret.getBytes(StandardCharsets.UTF_8).length >= TAMANHO_MINIMO_DO_SEGREDO,
                "JWT_SECRET precisa ter pelo menos " + TAMANHO_MINIMO_DO_SEGREDO
                + " caracteres. Gere com: openssl rand -base64 48");

        exigir(senhaDemo.length() >= TAMANHO_MINIMO_DA_SENHA,
                "DEMO_PASSWORD precisa ter pelo menos " + TAMANHO_MINIMO_DA_SENHA + " caracteres.");
    }

    private void exigir(boolean condicao, String mensagem) {
        if (!condicao) {
            throw new IllegalStateException("Configuração do perfil demo inválida: " + mensagem);
        }
    }
}
