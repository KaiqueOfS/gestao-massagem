package com.terapia.api.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.terapia.api.auth.dto.LoginRequest;
import com.terapia.api.auth.entity.RefreshTokenRepository;
import com.terapia.api.common.exception.CredenciaisInvalidasException;
import com.terapia.api.usuario.Usuario;
import com.terapia.api.usuario.UsuarioRepository;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

/**
 * Login com e-mail inexistente e login com senha errada precisam custar o
 * mesmo: UM BCrypt cada. Antes, so a senha errada pagava o BCrypt, e a diferenca
 * de tempo (9 ms contra 78 ms) revelava quais e-mails estao cadastrados, apesar
 * da mensagem identica. O teste conta as execucoes — e nao mede milissegundos,
 * que dependem da maquina.
 *
 * (A primeira versao da correcao rodava o BCrypt descartavel tambem quando a
 * conta existia e a senha estava errada: dois BCrypts, a diferenca so trocava de
 * lado. Foi achada medindo a API de verdade, e este teste a trava.)
 */
class AuthServiceTempoTest {

    private final UsuarioRepository usuarios = mock(UsuarioRepository.class);
    private final RefreshTokenRepository refreshTokens = mock(RefreshTokenRepository.class);
    private final JwtService jwt = mock(JwtService.class);
    private final LoginRateLimiter limiter = mock(LoginRateLimiter.class);
    // Custo baixo so para o teste ser rapido; o que importa e quantas vezes matches() roda.
    private final BCryptPasswordEncoder encoder = spy(new BCryptPasswordEncoder(4));

    private AuthService servico() {
        return new AuthService(usuarios, refreshTokens, encoder, jwt, limiter);
    }

    private Usuario usuarioComSenha(String senha) {
        return new Usuario("Terapeuta", "terapeuta@teste.com", encoder.encode(senha));
    }

    private static LoginRequest login(String email, String senha) {
        return new LoginRequest(email, senha);
    }

    @Test
    void emailInexistenteGastaUmBcrypt() {
        AuthService servico = servico();
        when(usuarios.findByEmail(anyString())).thenReturn(Optional.empty());
        org.mockito.Mockito.clearInvocations(encoder); // ignora o encode do hash descartavel no construtor

        assertThatThrownBy(() -> servico.login(login("ninguem@teste.com", "qualquer"), "1.2.3.4"))
                .isInstanceOf(CredenciaisInvalidasException.class);

        verify(encoder, times(1)).matches(anyString(), anyString());
    }

    @Test
    void senhaErradaGastaUmBcrypt_naoDois() {
        AuthService servico = servico();
        Usuario existente = usuarioComSenha("certa123");
        when(usuarios.findByEmail("terapeuta@teste.com")).thenReturn(Optional.of(existente));
        org.mockito.Mockito.clearInvocations(encoder);

        assertThatThrownBy(() -> servico.login(login("terapeuta@teste.com", "errada456"), "1.2.3.4"))
                .isInstanceOf(CredenciaisInvalidasException.class);

        verify(encoder, times(1)).matches(anyString(), anyString());
    }

    @Test
    void senhaCertaTambemGastaUmBcrypt() {
        AuthService servico = servico();
        Usuario existente = usuarioComSenha("certa123");
        when(usuarios.findByEmail("terapeuta@teste.com")).thenReturn(Optional.of(existente));
        when(jwt.gerarAccessToken(anyString())).thenReturn("token");
        when(jwt.gerarRefreshToken()).thenReturn("refresh");
        when(jwt.hashRefreshToken(anyString())).thenReturn("hash");
        when(jwt.getRefreshExpiracaoMs()).thenReturn(1000L);
        org.mockito.Mockito.clearInvocations(encoder);

        assertThat(servico.login(login("terapeuta@teste.com", "certa123"), "1.2.3.4").accessToken())
                .isEqualTo("token");

        verify(encoder, times(1)).matches(anyString(), anyString());
    }

    @Test
    void falhaDeInfraestruturaNaoGastaBcryptEDevolveATentativa() {
        AuthService servico = servico();
        when(usuarios.findByEmail(anyString())).thenThrow(new IllegalStateException("banco fora"));
        org.mockito.Mockito.clearInvocations(encoder);

        assertThatThrownBy(() -> servico.login(login("a@teste.com", "x"), "1.2.3.4"))
                .isInstanceOf(IllegalStateException.class);

        verify(encoder, never()).matches(anyString(), anyString());
        verify(limiter).desfazerTentativa(any(), any());
    }
}
