package com.terapia.api.auth;

import com.terapia.api.auth.dto.LoginRequest;
import com.terapia.api.auth.dto.LoginResponse;
import com.terapia.api.auth.dto.RefreshRequest;
import com.terapia.api.auth.dto.RefreshResponse;
import com.terapia.api.auth.entity.RefreshToken;
import com.terapia.api.auth.entity.RefreshTokenRepository;
import com.terapia.api.common.exception.CredenciaisInvalidasException;
import com.terapia.api.usuario.Usuario;
import com.terapia.api.usuario.UsuarioRepository;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Regras de autenticacao:
 *
 * - Email inexistente e senha errada retornam a mesma mensagem para nao
 *   revelar se um email esta cadastrado.
 * - Rotacao de refresh token: ao chamar /refresh, o token atual e revogado
 *   e um novo par (access + refresh) e emitido. O token anterior nao serve
 *   mais, mesmo que ainda esteja dentro do prazo de expiracao.
 * - Logout revoga todos os refresh tokens ativos da usuario.
 * - Tentativas sao contadas pelo LoginRateLimiter: apos o limite, novas
 *   tentativas daquele email+IP — ou daquele email, de qualquer origem — sao
 *   recusadas por alguns minutos.
 */
@Service
public class AuthService {

    private static final String MSG_CREDENCIAIS_INVALIDAS = "E-mail ou senha inválidos.";

    private final UsuarioRepository usuarioRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final LoginRateLimiter rateLimiter;

    /**
     * Hash descartavel para igualar o custo de "e-mail inexistente" ao de "senha
     * errada". Sem isto o BCrypt so rodava quando a conta existia, e a diferenca
     * de tempo (dezenas a centenas de ms) entregava quais e-mails estao
     * cadastrados, apesar da mensagem de erro identica.
     */
    private final String hashFicticio;

    public AuthService(UsuarioRepository usuarioRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            LoginRateLimiter rateLimiter) {
        this.usuarioRepository = usuarioRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.rateLimiter = rateLimiter;
        this.hashFicticio = passwordEncoder.encode(java.util.UUID.randomUUID().toString());
    }

    @Transactional
    public LoginResponse login(LoginRequest request, String ip) {
        // Reserva antes de conferir: a tentativa conta mesmo com outras em
        // andamento em paralelo (ver LoginRateLimiter).
        rateLimiter.registrarTentativa(request.email(), ip);

        Usuario usuario;
        try {
            Optional<Usuario> encontrado = usuarioRepository.findByEmail(request.email());
            if (encontrado.isEmpty()) {
                // Conta inexistente: gasta o MESMO unico BCrypt que gastaria conferindo uma
                // senha. So aqui — se rodasse tambem quando a conta existe e a senha esta
                // errada, essa tentativa pagaria dois BCrypts e a diferenca de tempo so
                // trocaria de lado (AuthServiceTempoTest conta as execucoes).
                passwordEncoder.matches(request.senha(), hashFicticio);
            }
            usuario = encontrado
                    .filter(u -> passwordEncoder.matches(request.senha(), u.getSenhaHash()))
                    .orElse(null);
        } catch (RuntimeException falhaDeInfraestrutura) {
            rateLimiter.desfazerTentativa(request.email(), ip);
            throw falhaDeInfraestrutura;
        }

        if (usuario == null) {
            // A reserva fica: e ela que conta como tentativa malsucedida.
            throw new CredenciaisInvalidasException(MSG_CREDENCIAIS_INVALIDAS);
        }

        rateLimiter.registrarSucesso(request.email(), ip);

        String accessToken = jwtService.gerarAccessToken(usuario.getEmail());
        String refreshTokenBruto = criarRefreshToken(usuario);

        return new LoginResponse(accessToken, refreshTokenBruto, usuario.getNome(), usuario.getEmail());
    }

    @Transactional
    public RefreshResponse refresh(RefreshRequest request) {
        String hash = jwtService.hashRefreshToken(request.refreshToken());

        RefreshToken rt = refreshTokenRepository.findByTokenHash(hash)
                .orElseThrow(AuthService::sessaoNaoRenovavel);

        // Rotacao atomica. Ler, conferir isValido() e so entao revogar deixava
        // uma janela entre a leitura e a escrita: duas renovacoes simultaneas
        // com o MESMO token liam "valido" as duas, e o sistema emitia duas
        // sessoes independentes a partir de um unico token. O UPDATE
        // condicional resolve no banco — quem consome de fato e quem muda a
        // linha, e o banco so deixa isso acontecer uma vez.
        int consumidos = refreshTokenRepository.consumir(hash, LocalDateTime.now());
        if (consumidos == 0) {
            // Perdeu a corrida, ou o token ja tinha sido usado/revogado/expirado.
            throw sessaoNaoRenovavel();
        }

        String novoAccessToken = jwtService.gerarAccessToken(rt.getUsuario().getEmail());
        String novoRefreshTokenBruto = criarRefreshToken(rt.getUsuario());

        return new RefreshResponse(novoAccessToken, novoRefreshTokenBruto);
    }

    /**
     * Resposta unica para toda recusa de renovacao: token que nunca existiu,
     * token ja consumido, revogado ou expirado, e o perdedor de uma corrida.
     *
     * Distinguir esses casos daria a quem testa um token um jeito de saber se
     * ele existiu algum dia — e, portanto, um oraculo para sondar tokens.
     * Externamente todos sao o mesmo 401 com o mesmo texto.
     */
    private static CredenciaisInvalidasException sessaoNaoRenovavel() {
        return new CredenciaisInvalidasException(
                "Não foi possível renovar a sessão. Entre novamente.");
    }

    /**
     * Encerra a sessao: revoga os refresh tokens no banco E invalida os access
     * tokens ja emitidos. Sem a segunda parte, o access token — que e
     * stateless — continuaria abrindo prontuario por ate 15 minutos depois de
     * a terapeuta sair.
     */
    @Transactional
    public void logout(String emailAutenticado) {
        // A identidade vem do access token ja validado pelo filtro, nao do
        // corpo da requisicao. Antes o usuario era derivado do refresh token:
        // se ele nao conferisse — token velho, ja rotacionado, outra aba — o
        // ifPresent nao executava nada e o endpoint ainda devolvia 204.
        Usuario usuario = usuarioRepository.findByEmail(emailAutenticado)
                .orElseThrow(() -> new CredenciaisInvalidasException("Sessão inválida."));

        refreshTokenRepository.revogarTodosDoUsuario(usuario.getId());
        usuario.invalidarTokensAnteriores();
        usuarioRepository.save(usuario);
    }

    // -------------------------------------------------------------------------

    private String criarRefreshToken(Usuario usuario) {
        String tokenBruto = jwtService.gerarRefreshToken();
        String hash = jwtService.hashRefreshToken(tokenBruto);
        long expiracaoMs = jwtService.getRefreshExpiracaoMs();
        LocalDateTime expiraEm = LocalDateTime.now()
                .plus(expiracaoMs, ChronoUnit.MILLIS);

        RefreshToken rt = new RefreshToken(usuario, hash, expiraEm);
        refreshTokenRepository.save(rt);

        return tokenBruto;
    }
}
