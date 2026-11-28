package com.foodhub.user.repository;

import com.foodhub.user.entity.PasswordResetToken;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PasswordResetTokenRepository extends JpaRepository<PasswordResetToken, Long> {

    Optional<PasswordResetToken> findTopByEmailIgnoreCaseAndUsedFalseOrderByCreatedAtDesc(String email);

    List<PasswordResetToken> findByEmailIgnoreCaseAndUsedFalse(String email);
}
