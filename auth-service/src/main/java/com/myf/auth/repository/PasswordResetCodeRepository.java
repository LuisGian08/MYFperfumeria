package com.myf.auth.repository;

import com.myf.auth.entity.PasswordResetCode;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import java.time.Instant;
import java.util.Optional;

public interface PasswordResetCodeRepository extends JpaRepository<PasswordResetCode, Long> {
    long countByUsuarioIdAndFechaCreacionAfter(Long usuarioId, Instant fecha);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<PasswordResetCode> findFirstByUsuarioIdAndUsadoEnIsNullOrderByFechaCreacionDesc(Long usuarioId);

    long deleteByUsuarioIdAndUsadoEnIsNull(Long usuarioId);

    long deleteByFechaCreacionBefore(Instant fecha);
}
