package com.foodhub.user.service;

import com.foodhub.user.dto.SendRegisterOtpRequest;
import com.foodhub.user.entity.EmailVerificationToken;
import com.foodhub.user.exception.AppException;
import com.foodhub.user.repository.EmailVerificationTokenRepository;
import com.foodhub.user.repository.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class EmailVerificationService {

    private static final int MAX_ATTEMPTS = 5;
    private static final long RESEND_COOLDOWN_SECONDS = 60;

    private final UserRepository userRepository;
    private final EmailVerificationTokenRepository tokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final EmailService emailService;
    private final SecureRandom secureRandom = new SecureRandom();

    @Value("${app.mail.otp-expiration-minutes:10}")
    private int otpExpirationMinutes;

    public EmailVerificationService(UserRepository userRepository,
                                    EmailVerificationTokenRepository tokenRepository,
                                    PasswordEncoder passwordEncoder,
                                    EmailService emailService) {
        this.userRepository = userRepository;
        this.tokenRepository = tokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.emailService = emailService;
    }

    @Transactional
    public Map<String, Object> sendRegistrationOtp(SendRegisterOtpRequest request) {
        String normalizedEmail = request.getEmail().trim().toLowerCase();

        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new AppException(HttpStatus.CONFLICT, "Email này đã được đăng ký trong hệ thống");
        }

        // Chống gửi spam liên tục trong vòng 60 giây
        tokenRepository.findTopByEmailIgnoreCaseAndUsedFalseOrderByCreatedAtDesc(normalizedEmail)
                .ifPresent(latest -> {
                    long secondsElapsed = Duration.between(latest.getCreatedAt(), LocalDateTime.now()).getSeconds();
                    if (secondsElapsed >= 0 && secondsElapsed < RESEND_COOLDOWN_SECONDS) {
                        long waitSeconds = RESEND_COOLDOWN_SECONDS - secondsElapsed;
                        throw new AppException(
                                HttpStatus.TOO_MANY_REQUESTS,
                                "Vui lòng đợi " + waitSeconds + " giây trước khi yêu cầu gửi lại mã xác minh"
                        );
                    }
                });

        // Vô hiệu hóa các mã cũ chưa sử dụng của email này
        List<EmailVerificationToken> oldTokens = tokenRepository.findByEmailIgnoreCaseAndUsedFalse(normalizedEmail);
        if (!oldTokens.isEmpty()) {
            oldTokens.forEach(t -> t.setUsed(true));
            tokenRepository.saveAll(oldTokens);
        }

        String otp = String.format("%06d", secureRandom.nextInt(1_000_000));
        EmailVerificationToken token = new EmailVerificationToken();
        token.setEmail(normalizedEmail);
        token.setOtpHash(passwordEncoder.encode(otp));
        token.setExpiresAt(LocalDateTime.now().plusMinutes(otpExpirationMinutes));
        token.setUsed(false);
        token.setAttempts(0);
        tokenRepository.save(token);

        boolean sentViaSmtp = emailService.sendRegisterVerificationOtp(
                normalizedEmail,
                request.getFullName(),
                otp,
                otpExpirationMinutes
        );

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("email", normalizedEmail);
        result.put("expiresInMinutes", otpExpirationMinutes);
        result.put("deliveryMode", sentViaSmtp ? "SMTP" : "LOG_ONLY");
        return result;
    }

    @Transactional(noRollbackFor = AppException.class)
    public void verifyAndConsumeOtp(String normalizedEmail, String rawOtp) {
        String otp = rawOtp != null ? rawOtp.trim() : "";

        EmailVerificationToken token = tokenRepository
                .findTopByEmailIgnoreCaseAndUsedFalseOrderByCreatedAtDesc(normalizedEmail)
                .orElseThrow(() -> new AppException(
                        HttpStatus.BAD_REQUEST,
                        "Mã xác minh email không tồn tại hoặc đã được sử dụng. Vui lòng yêu cầu gửi mã mới."
                ));

        if (token.getExpiresAt().isBefore(LocalDateTime.now())) {
            token.setUsed(true);
            tokenRepository.save(token);
            throw new AppException(
                    HttpStatus.BAD_REQUEST,
                    "Mã xác minh email đã hết hạn. Vui lòng yêu cầu gửi mã mới."
            );
        }

        if (token.getAttempts() >= MAX_ATTEMPTS) {
            token.setUsed(true);
            tokenRepository.save(token);
            throw new AppException(
                    HttpStatus.BAD_REQUEST,
                    "Bạn đã nhập sai mã xác minh quá " + MAX_ATTEMPTS + " lần. Vui lòng yêu cầu gửi mã mới."
            );
        }

        if (!passwordEncoder.matches(otp, token.getOtpHash())) {
            int nextAttempts = token.getAttempts() + 1;
            token.setAttempts(nextAttempts);
            if (nextAttempts >= MAX_ATTEMPTS) {
                token.setUsed(true);
                tokenRepository.save(token);
                throw new AppException(
                        HttpStatus.BAD_REQUEST,
                        "Mã xác minh email không chính xác. Bạn đã nhập sai quá " + MAX_ATTEMPTS + " lần, vui lòng yêu cầu gửi mã mới."
                );
            }
            tokenRepository.save(token);
            int remaining = MAX_ATTEMPTS - nextAttempts;
            throw new AppException(
                    HttpStatus.BAD_REQUEST,
                    "Mã xác minh email không chính xác (còn " + remaining + " lần thử)"
            );
        }

        token.setUsed(true);
        tokenRepository.save(token);
    }
}
