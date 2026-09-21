package com.terapia.api.auth;

import com.terapia.api.common.exception.DependenciaIndisponivelException;
import com.terapia.api.common.exception.ErrorResponse;
import com.terapia.api.usuario.Usuario;
import com.terapia.api.usuario.UsuarioRepository;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.ObjectMapper;

/**
 * Le o header Authorization: Bearer <token>, valida o access token JWT e, se
 * tudo conferir, popula o SecurityContextHolder com o email da terapeuta.
 *
 * Assinatura valida nao basta. Duas checagens adicionais acontecem aqui, e
 * ambas exigem ir ao banco:
 *
 * 1. O subject precisa corresponder a uma conta que existe. Sem isso, um
 *    token assinado para um email que nunca esteve no banco — ou para uma
 *    conta ja removida — continuaria abrindo prontuario.
 *
 * 2. O token precisa ter sido emitido depois da ultima invalidacao da conta.
 *    E o que faz o logout encerrar a sessao de verdade: o refresh token e
 *    revogado no banco, mas o access token e stateless e, sem esta marca,
 *    seguiria valido por ate 15 minutos depois de a terapeuta sair.
 *
 * O custo e uma consulta por email (unique, indexado) por requisicao — irrelevante
 * para um sistema de uma usuaria, e o preco certo para dado clinico.
 *
 * Token ausente ou invalido: a requisicao segue sem autenticacao — quem decide
 * o 401 e a regra de autorizacao do SecurityConfig via RestAuthenticationEntryPoint.
 *
 * Nao e @Component de proposito: evita o duplo registro que ocorre quando um
 * OncePerRequestFilter e ao mesmo tempo bean Spring e filtro do SecurityChain.
 */
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String PREFIXO_BEARER = "Bearer ";
    private static final Logger log = LoggerFactory.getLogger(JwtAuthenticationFilter.class);

    private final JwtService jwtService;
    private final UsuarioRepository usuarioRepository;
    private final ObjectMapper objectMapper;

    public JwtAuthenticationFilter(JwtService jwtService, UsuarioRepository usuarioRepository,
            ObjectMapper objectMapper) {
        this.jwtService = jwtService;
        this.usuarioRepository = usuarioRepository;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {

        try {
            autenticar(request.getHeader("Authorization"));
        } catch (DependenciaIndisponivelException e) {
            // Este filtro roda antes do DispatcherServlet, entao o
            // GlobalExceptionHandler nao alcanca o que e lancado aqui: a
            // resposta precisa ser escrita na mao. Sem isto, a falha do banco
            // terminava como 401 e o frontend deslogava a terapeuta no meio
            // de um incidente, dizendo que a sessao dela tinha expirado.
            log.warn("Autenticacao indisponivel: {}", e.getCause().getClass().getSimpleName());
            responderIndisponivel(response);
            return;
        }
        filterChain.doFilter(request, response);
    }

    private void responderIndisponivel(HttpServletResponse response) throws IOException {
        response.setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
        response.setContentType("application/json");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write(objectMapper.writeValueAsString(
                ErrorResponse.of(503, "SERVICO_INDISPONIVEL",
                        "O sistema está temporariamente indisponível. "
                        + "Sua sessão continua válida — tente novamente em instantes.")));
    }

    private void autenticar(String authorization) {
        if (authorization == null || !authorization.startsWith(PREFIXO_BEARER)) {
            return;
        }
        String token = authorization.substring(PREFIXO_BEARER.length());
        if (token.isBlank()) {
            return;
        }

        Claims claims;
        try {
            claims = jwtService.validarAccessToken(token);
        } catch (JwtException | IllegalArgumentException e) {
            log.debug("Access token inválido ou expirado: {}", e.getClass().getSimpleName());
            return;
        }

        Optional<Usuario> usuario;
        try {
            usuario = usuarioRepository.findByEmail(claims.getSubject());
        } catch (DataAccessException e) {
            // Banco fora do ar. Nao da para afirmar que o token e invalido —
            // so que nao foi possivel conferir. Tratar como "nao autenticado"
            // faria o frontend limpar a sessao por causa de uma falha de
            // infraestrutura que nao tem nada a ver com a credencial.
            throw new DependenciaIndisponivelException("Banco indisponivel na autenticacao", e);
        }
        if (usuario.isEmpty()) {
            log.debug("Access token com assinatura valida para conta inexistente — recusado.");
            return;
        }

        if (emitidoAntesDaInvalidacao(claims, usuario.get())) {
            log.debug("Access token anterior ao ultimo logout da conta — recusado.");
            return;
        }

        var auth = new UsernamePasswordAuthenticationToken(usuario.get().getEmail(), null, List.of());
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    /**
     * Comparacao em milissegundos, e nao pelo 'iat' em segundos: login e
     * logout podem cair no mesmo segundo, e ai um token revogado passaria.
     * A comparacao e estrita (menor que) para que um login feito logo apos o
     * logout nao seja derrubado junto com os tokens antigos.
     */
    private boolean emitidoAntesDaInvalidacao(Claims claims, Usuario usuario) {
        if (usuario.getTokensValidosApos() == null) {
            return false;
        }
        long corte = usuario.getTokensValidosApos()
                .atZone(ZoneId.systemDefault())
                .toInstant()
                .toEpochMilli();
        return jwtService.emissaoEmMillis(claims) < corte;
    }
}
