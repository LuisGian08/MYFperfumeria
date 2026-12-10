package com.myf.auth.service;

import com.myf.auth.entity.PasswordResetCode;
import com.myf.auth.entity.Usuario;
import com.myf.auth.repository.PasswordResetCodeRepository;
import com.myf.auth.repository.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PasswordResetServiceTest {
    @Mock private UsuarioRepository users;
    @Mock private PasswordResetCodeRepository codes;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private PasswordResetEmailService emailService;
    private PasswordResetService service;

    @BeforeEach
    void setUp() {
        service = new PasswordResetService(users, codes, passwordEncoder, emailService);
    }

    @Test
    void requestStoresOnlyCodeHashAndSendsCodeToExistingAccount() {
        Usuario user = user();
        when(users.findForPasswordRecoveryByCorreo("ana@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.encode(anyString())).thenReturn("hashed-code");

        service.solicitarCodigo(" ANA@example.com ");

        ArgumentCaptor<PasswordResetCode> captor = ArgumentCaptor.forClass(PasswordResetCode.class);
        verify(codes).save(captor.capture());
        assertThat(captor.getValue().getCodeHash()).isEqualTo("hashed-code");
        assertThat(Duration.between(captor.getValue().getFechaCreacion(), captor.getValue().getExpiraEn()))
                .isEqualTo(Duration.ofMinutes(10));
        verify(emailService).enviarCodigo(eq(user.getCorreo()), argThat(code -> code.matches("[0-9]{6}")));
    }

    @Test
    void requestForUnknownAccountDoesNotSendEmail() {
        when(users.findForPasswordRecoveryByCorreo("missing@example.com")).thenReturn(Optional.empty());

        service.solicitarCodigo("missing@example.com");

        verifyNoInteractions(codes, passwordEncoder, emailService);
    }

    @Test
    void requestIsThrottledAfterThreeCodesInOneHour() {
        Usuario user = user();
        when(users.findForPasswordRecoveryByCorreo("ana@example.com")).thenReturn(Optional.of(user));
        when(codes.countByUsuarioIdAndFechaCreacionAfter(eq(user.getId()), any(Instant.class))).thenReturn(3L);

        service.solicitarCodigo("ana@example.com");

        verify(codes, never()).save(any(PasswordResetCode.class));
        verifyNoInteractions(passwordEncoder, emailService);
    }

    @Test
    void validCodeChangesPasswordAndCanOnlyBeUsedOnce() {
        Usuario user = user();
        PasswordResetCode code = activeCode(user.getId());
        when(users.findForPasswordRecoveryByCorreo("ana@example.com")).thenReturn(Optional.of(user));
        when(codes.findFirstByUsuarioIdAndUsadoEnIsNullOrderByFechaCreacionDesc(user.getId()))
                .thenReturn(Optional.of(code));
        when(passwordEncoder.matches("123456", "hashed-code")).thenReturn(true);
        when(passwordEncoder.encode("new-password")).thenReturn("new-password-hash");

        service.restablecerContrasena("ana@example.com", "123456", "new-password");

        assertThat(code.getUsadoEn()).isNotNull();
        assertThat(user.getPasswordHash()).isEqualTo("new-password-hash");
        assertThat(user.getFailedLoginAttempts()).isZero();
        assertThat(user.getLockedUntil()).isNull();
        verify(codes).save(code);
        verify(users).save(user);
    }

    @Test
    void validCodeCanBeCheckedBeforePasswordIsChanged() {
        Usuario user = user();
        PasswordResetCode code = activeCode(user.getId());
        when(users.findForPasswordRecoveryByCorreo("ana@example.com")).thenReturn(Optional.of(user));
        when(codes.findFirstByUsuarioIdAndUsadoEnIsNullOrderByFechaCreacionDesc(user.getId()))
                .thenReturn(Optional.of(code));
        when(passwordEncoder.matches("123456", "hashed-code")).thenReturn(true);

        service.validarCodigo("ana@example.com", "123456");

        assertThat(code.getUsadoEn()).isNull();
        assertThat(user.getPasswordHash()).isEqualTo("old-hash");
        verify(codes, never()).save(any(PasswordResetCode.class));
        verify(users, never()).save(any(Usuario.class));
    }

    @Test
    void invalidCodeIncrementsAttemptsAndReturnsGenericError() {
        Usuario user = user();
        PasswordResetCode code = activeCode(user.getId());
        when(users.findForPasswordRecoveryByCorreo("ana@example.com")).thenReturn(Optional.of(user));
        when(codes.findFirstByUsuarioIdAndUsadoEnIsNullOrderByFechaCreacionDesc(user.getId()))
                .thenReturn(Optional.of(code));
        when(passwordEncoder.matches("000000", "hashed-code")).thenReturn(false);

        assertThatThrownBy(() -> service.restablecerContrasena("ana@example.com", "000000", "new-password"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("El código es inválido o ha expirado.");

        assertThat(code.getIntentos()).isEqualTo(1);
        assertThat(code.getUsadoEn()).isNull();
        verify(codes).save(code);
        verify(users, never()).save(any(Usuario.class));
    }

    @Test
    void invalidCodeDuringValidationIncrementsAttempts() {
        Usuario user = user();
        PasswordResetCode code = activeCode(user.getId());
        when(users.findForPasswordRecoveryByCorreo("ana@example.com")).thenReturn(Optional.of(user));
        when(codes.findFirstByUsuarioIdAndUsadoEnIsNullOrderByFechaCreacionDesc(user.getId()))
                .thenReturn(Optional.of(code));
        when(passwordEncoder.matches("000000", "hashed-code")).thenReturn(false);

        assertThatThrownBy(() -> service.validarCodigo("ana@example.com", "000000"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("El código es inválido o ha expirado.");

        assertThat(code.getIntentos()).isEqualTo(1);
        verify(codes).save(code);
        verify(users, never()).save(any(Usuario.class));
    }

    @Test
    void expiredCodeIsMarkedUsedAndCannotChangePassword() {
        Usuario user = user();
        PasswordResetCode code = activeCode(user.getId());
        code.setExpiraEn(Instant.now().minusSeconds(1));
        when(users.findForPasswordRecoveryByCorreo("ana@example.com")).thenReturn(Optional.of(user));
        when(codes.findFirstByUsuarioIdAndUsadoEnIsNullOrderByFechaCreacionDesc(user.getId()))
                .thenReturn(Optional.of(code));

        assertThatThrownBy(() -> service.restablecerContrasena("ana@example.com", "123456", "new-password"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("El código es inválido o ha expirado.");

        assertThat(code.getUsadoEn()).isNotNull();
        verify(codes).save(code);
        verify(users, never()).save(any(Usuario.class));
        verifyNoInteractions(passwordEncoder);
    }

    private Usuario user() {
        Usuario user = new Usuario();
        user.setId(42L);
        user.setCorreo("ana@example.com");
        user.setPasswordHash("old-hash");
        user.setFailedLoginAttempts(2);
        user.setLockedUntil(Instant.now().plusSeconds(120));
        return user;
    }

    private PasswordResetCode activeCode(Long userId) {
        PasswordResetCode code = new PasswordResetCode();
        code.setUsuarioId(userId);
        code.setCodeHash("hashed-code");
        code.setFechaCreacion(Instant.now());
        code.setExpiraEn(Instant.now().plus(Duration.ofMinutes(10)));
        return code;
    }
}
