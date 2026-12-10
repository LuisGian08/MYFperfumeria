package com.myf.auth.service;

import com.myf.auth.entity.PasswordResetCode;
import com.myf.auth.entity.Usuario;
import com.myf.auth.repository.PasswordResetCodeRepository;
import com.myf.auth.repository.UsuarioRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;

@Service
public class PasswordResetService {
    private static final int MAX_REQUESTS_PER_HOUR = 3;
    private static final int MAX_CODE_ATTEMPTS = 5;
    private static final Duration REQUEST_COOLDOWN = Duration.ofMinutes(1);
    private static final Duration CODE_LIFETIME = Duration.ofMinutes(10);
    private static final Duration CODE_RETENTION = Duration.ofHours(24);
    private static final String INVALID_CODE_MESSAGE = "El código es inválido o ha expirado.";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final UsuarioRepository users;
    private final PasswordResetCodeRepository codes;
    private final PasswordEncoder passwordEncoder;
    private final PasswordResetEmailService emailService;

    public PasswordResetService(UsuarioRepository users, PasswordResetCodeRepository codes,
                                PasswordEncoder passwordEncoder, PasswordResetEmailService emailService) {
        this.users = users;
        this.codes = codes;
        this.passwordEncoder = passwordEncoder;
        this.emailService = emailService;
    }

    @Transactional
    public void solicitarCodigo(String correo) {
        String normalizedEmail = correo.trim().toLowerCase(Locale.ROOT);
        Usuario user = users.findForPasswordRecoveryByCorreo(normalizedEmail).orElse(null);
        if (user == null) {
            return;
        }

        Instant now = Instant.now();
        codes.deleteByFechaCreacionBefore(now.minus(CODE_RETENTION));
        if (codes.countByUsuarioIdAndFechaCreacionAfter(user.getId(), now.minus(Duration.ofHours(1)))
                >= MAX_REQUESTS_PER_HOUR) {
            return;
        }

        PasswordResetCode activeCode = codes
                .findFirstByUsuarioIdAndUsadoEnIsNullOrderByFechaCreacionDesc(user.getId())
                .orElse(null);
        if (activeCode != null && activeCode.getFechaCreacion().isAfter(now.minus(REQUEST_COOLDOWN))) {
            return;
        }

        codes.deleteByUsuarioIdAndUsadoEnIsNull(user.getId());
        String plainCode = String.format(Locale.ROOT, "%06d", RANDOM.nextInt(1_000_000));
        PasswordResetCode resetCode = new PasswordResetCode();
        resetCode.setUsuarioId(user.getId());
        resetCode.setCodeHash(passwordEncoder.encode(plainCode));
        resetCode.setFechaCreacion(now);
        resetCode.setExpiraEn(now.plus(CODE_LIFETIME));
        codes.save(resetCode);
        emailService.enviarCodigo(user.getCorreo(), plainCode);
    }

    @Transactional(noRollbackFor = IllegalArgumentException.class)
    public void validarCodigo(String correo, String codigo) {
        verificarCodigo(correo, codigo);
    }

    @Transactional(noRollbackFor = IllegalArgumentException.class)
    public void restablecerContrasena(String correo, String codigo, String passwordNueva) {
        PasswordResetVerification verification = verificarCodigo(correo, codigo);
        PasswordResetCode resetCode = verification.code();
        Usuario user = verification.user();
        resetCode.setUsadoEn(Instant.now());
        user.setPasswordHash(passwordEncoder.encode(passwordNueva));
        user.setFailedLoginAttempts(0);
        user.setLockedUntil(null);
        codes.save(resetCode);
        users.save(user);
    }

    private PasswordResetVerification verificarCodigo(String correo, String codigo) {
        String normalizedEmail = correo.trim().toLowerCase(Locale.ROOT);
        Usuario user = users.findForPasswordRecoveryByCorreo(normalizedEmail)
                .orElseThrow(() -> new IllegalArgumentException(INVALID_CODE_MESSAGE));
        PasswordResetCode resetCode = codes
                .findFirstByUsuarioIdAndUsadoEnIsNullOrderByFechaCreacionDesc(user.getId())
                .orElseThrow(() -> new IllegalArgumentException(INVALID_CODE_MESSAGE));

        Instant now = Instant.now();
        if (!now.isBefore(resetCode.getExpiraEn()) || resetCode.getIntentos() >= MAX_CODE_ATTEMPTS) {
            resetCode.setUsadoEn(now);
            codes.save(resetCode);
            throw new IllegalArgumentException(INVALID_CODE_MESSAGE);
        }

        if (!passwordEncoder.matches(codigo, resetCode.getCodeHash())) {
            int attempts = resetCode.getIntentos() + 1;
            resetCode.setIntentos(attempts);
            if (attempts >= MAX_CODE_ATTEMPTS) {
                resetCode.setUsadoEn(now);
            }
            codes.save(resetCode);
            throw new IllegalArgumentException(INVALID_CODE_MESSAGE);
        }

        return new PasswordResetVerification(user, resetCode);
    }

    private record PasswordResetVerification(Usuario user, PasswordResetCode code) {}
}
