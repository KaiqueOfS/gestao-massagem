package com.terapia.api.auth;

import com.terapia.api.auth.dto.LoginRequest;
import com.terapia.api.auth.dto.LoginResponse;
import com.terapia.api.auth.dto.RefreshRequest;
import com.terapia.api.auth.dto.RefreshResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest request, HttpServletRequest http) {
        return authService.login(request, ipDe(http));
    }

    @PostMapping("/refresh")
    public RefreshResponse refresh(@Valid @RequestBody RefreshRequest request) {
        return authService.refresh(request);
    }

    /**
     * Exige autenticacao (ver SecurityConfig) e revoga pela identidade do
     * access token, nao pelo corpo. O refresh token deixou de ser necessario:
     * antes, um valor que nao batesse fazia o metodo nao revogar nada e ainda
     * devolver 204 — a terapeuta via "saiu" e a sessao seguia aberta.
     *
     * Responde sempre 204 para quem esta autenticado, tenha ou nao enviado
     * refresh token valido: o resultado nao pode revelar se um token existe.
     */
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(Authentication autenticacao) {
        authService.logout(autenticacao.getName());
        return ResponseEntity.noContent().build();
    }

    /**
     * Atras de um proxy (Railway, Vercel) o IP real chega em X-Forwarded-For;
     * o primeiro elemento da lista e o cliente original.
     */
    private String ipDe(HttpServletRequest http) {
        String encaminhado = http.getHeader("X-Forwarded-For");
        if (encaminhado != null && !encaminhado.isBlank()) {
            return encaminhado.split(",")[0].trim();
        }
        return http.getRemoteAddr();
    }
}
