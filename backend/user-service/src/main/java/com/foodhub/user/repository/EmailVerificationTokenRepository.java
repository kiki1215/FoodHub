package com.foodhub.user.repository;

import com.foodhub.user.entity.EmailVerificationToken;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface EmailVerificationTokenRepository extends JpaRepository<EmailVerificationToken, Long> {

    Optional<EmailVerificationToken> findTopByEmailIgnoreCaseAndUsedFalseOrderByCreatedAtDesc(String email);

    List<EmailVerificationToken> findByEmailIgnoreCaseAndUsedFalse(String email);
}
