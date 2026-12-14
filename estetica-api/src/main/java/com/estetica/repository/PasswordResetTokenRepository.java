package com.estetica.repository;

import com.estetica.model.PasswordResetToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PasswordResetTokenRepository extends JpaRepository<PasswordResetToken, Long> {
    List<PasswordResetToken> findByTipoContaAndContaIdAndUsadoFalse(String tipoConta, Long contaId);
    Optional<PasswordResetToken> findTopByTipoContaAndContaIdAndUsadoFalseOrderByCriadoEmDesc(String tipoConta, Long contaId);
}
