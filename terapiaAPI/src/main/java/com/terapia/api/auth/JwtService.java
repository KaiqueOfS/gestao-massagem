package com.terapia.api.auth;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.Date;
import java.util.HexFormat;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Responsabilidades:
 * 1. Gerar e validar access tokens JWT (curtos, HS256, subject = email).
 * 2. Gerar refresh tokens opacos (UUID aleatorio) e calcular seu hash
 *    SHA-256 para persistencia.
 *
 * Nao conhece HTTP, SecurityContext nem repositorios — isolada de proposito.
 */
@Service
public class JwtService {

    /** Instante de emissao em milissegundos — ver gerarAccessToken. */
    private static final String CLAIM_EMISSAO_MS = "ems";

    private final SecretKey chave;
    private final long expiracaoMs;
    private final long refreshExpiracaoMs;

    public JwtService(
            @Value("${jwt.secret}") String secret,
            @Value("${jwt.expiration-ms}") long expiracaoMs,
            @Value("${jwt.refresh-expiration-ms}") long refreshExpiracaoMs) {
        this.chave = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.expiracaoMs = expiracaoMs;
        this.refreshExpiracaoMs = refreshExpiracaoMs;
    }

    // -------------------------------------------------------------------------
    // Access token (JWT curto — 15 min por padrao)
    // -------------------------------------------------------------------------

    /**
     * Gera um access token cujo subject e o email da usuaria.
     *
     * Alem do 'iat' padrao, grava o instante de emissao em milissegundos no
     * claim 'ems'. O 'iat' tem precisao de segundos, o que e grosseiro demais
     * para a invalidacao por logout: um token emitido e revogado dentro do
     * mesmo segundo sobreviveria a comparacao.
     */
    public String gerarAccessToken(String email) {
        Instant agora = Instant.now();
        return Jwts.builder()
                .subject(email)
                .issuedAt(Date.from(agora))
                .claim(CLAIM_EMISSAO_MS, agora.toEpochMilli())
                .expiration(Date.from(agora.plusMillis(expiracaoMs)))
                .signWith(chave, Jwts.SIG.HS256)
                .compact();
    }

    /**
     * Instante de emissao do token em milissegundos. Cai para o 'iat' em
     * segundos se o claim nao existir.
     */
    public long emissaoEmMillis(io.jsonwebtoken.Claims claims) {
        Long ems = claims.get(CLAIM_EMISSAO_MS, Long.class);
        if (ems != null) {
            return ems;
        }
        Date iat = claims.getIssuedAt();
        return iat != null ? iat.getTime() : 0L;
    }

    /**
     * Valida assinatura e expiracao do access token; retorna os claims.
     * JwtException propaga se inválido, expirado ou malformado.
     */
    public Claims validarAccessToken(String token) {
        return Jwts.parser()
                .verifyWith(chave)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    /** Extrai o subject (email) de um access token valido. */
    public String extrairEmail(String token) {
        return validarAccessToken(token).getSubject();
    }

    // -------------------------------------------------------------------------
    // Refresh token (opaco — UUID aleatorio com hash SHA-256)
    // -------------------------------------------------------------------------

    /** Gera um refresh token opaco (UUID). Deve ser retornado ao cliente. */
    public String gerarRefreshToken() {
        return UUID.randomUUID().toString();
    }

    /** Calcula o SHA-256 hex do token bruto para persistencia no banco. */
    public String hashRefreshToken(String tokenBruto) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(tokenBruto.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            // SHA-256 e garantido por todas as JVMs conformes com Java SE.
            throw new IllegalStateException("SHA-256 nao disponivel", e);
        }
    }

    /** Tempo de expiracao do refresh token em milissegundos. */
    public long getRefreshExpiracaoMs() {
        return refreshExpiracaoMs;
    }
}
