package com.terapia.api.config;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

/**
 * Recusa subir em producao com credencial de desenvolvimento.
 *
 * O application-prod.yml ja cobre o caso "variavel ausente" (o placeholder
 * sem default faz o Spring falhar). Falta o caso "variavel presente, mas com
 * o valor de desenvolvimento" — copiar o .env de dev para o servidor, por
 * exemplo. Esses valores estao versionados no repositorio: com eles, qualquer
 * pessoa que leia o codigo assina um token valido e abre qualquer prontuario.
 *
 * Fora do perfil de producao nada e bloqueado: desenvolvimento continua
 * subindo com um comando so, apenas com um aviso no log.
 */
@Configuration
public class ValidacaoDeProducao {

    private static final Logger log = LoggerFactory.getLogger(ValidacaoDeProducao.class);

    private static final String PERFIL_PRODUCAO = "prod";

    /**
     * Valores presentes no repositorio; servem para desenvolvimento e nada mais.
     * Visivel no pacote: a ValidacaoDeDemo recusa o mesmo valor.
     */
    static final String SECRET_DE_DESENVOLVIMENTO =
            "terapia-dev-secret-troque-isto-em-producao-1234567890";
    private static final String SENHA_BANCO_DE_DESENVOLVIMENTO = "terapia_dev_only";

    private final Environment environment;
    private final String jwtSecret;
    private final String senhaBanco;
    private final String origensCors;

    public ValidacaoDeProducao(Environment environment,
            @Value("${jwt.secret}") String jwtSecret,
            @Value("${spring.datasource.password:}") String senhaBanco,
            @Value("${app.cors.allowed-origins:}") String origensCors) {
        this.environment = environment;
        this.jwtSecret = jwtSecret;
        this.senhaBanco = senhaBanco;
        this.origensCors = origensCors;
    }

    @PostConstruct
    public void verificar() {
        boolean producao = environment.matchesProfiles(PERFIL_PRODUCAO);

        if (!producao) {
            if (SECRET_DE_DESENVOLVIMENTO.equals(jwtSecret)) {
                log.warn("Usando o JWT_SECRET de desenvolvimento. Em produção, defina JWT_SECRET "
                        + "e suba com SPRING_PROFILES_ACTIVE=prod.");
            }
            return;
        }

        exigir(!SECRET_DE_DESENVOLVIMENTO.equals(jwtSecret),
                "JWT_SECRET está com o valor de desenvolvimento, que é público no repositório. "
                + "Gere um segredo forte e exclusivo deste ambiente.");

        exigir(!SENHA_BANCO_DE_DESENVOLVIMENTO.equals(senhaBanco),
                "DB_PASSWORD esta com a senha de desenvolvimento. Use a credencial real do banco.");

        exigir(!origensCors.isBlank() && !origensCors.contains("*"),
                "CORS_ALLOWED_ORIGINS precisa listar os dominios reais do frontend, sem curinga.");

        exigir(!origensCors.contains("localhost"),
                "CORS_ALLOWED_ORIGINS ainda aponta para localhost.");
    }

    private void exigir(boolean condicao, String mensagem) {
        if (!condicao) {
            // IllegalStateException no @PostConstruct aborta o startup: e o
            // comportamento desejado. Subir errado seria pior que nao subir.
            throw new IllegalStateException("Configuração de produção inválida: " + mensagem);
        }
    }
}
