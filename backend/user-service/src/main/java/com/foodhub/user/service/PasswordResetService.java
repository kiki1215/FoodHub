package com.foodhub.user.service;

import com.foodhub.user.dto.ForgotPasswordRequest;
import com.foodhub.user.dto.ResetPasswordRequest;
import com.foodhub.user.entity.PasswordResetToken;
import com.foodhub.user.entity.User;
import com.foodhub.user.exception.AppException;
import com.foodhub.user.repository.PasswordResetTokenRepository;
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
public class PasswordResetService {

    private static final int MAX_ATTEMPTS = 5;
    private static final long RESEND_COOLDOWN_SECONDS = 60;

    private final UserRepository userRepository;
    private final PasswordResetTokenRepository tokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final EmailService emailService;
    private final SecureRandom secureRandom = new SecureRandom();

    @Value("${app.mail.otp-expiration-minutes:10}")
    private int otpExpirationMinutes;

    public PasswordResetService(UserRepository userRepository,
                                PasswordResetTokenRepository tokenRepository,
                                PasswordEncoder passwordEncoder,
                                EmailService emailService) {
        this.userRepository = userRepository;
        this.tokenRepository = tokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.emailService = emailService;
    }

    @Transactional
    public Map<String, Object> requestPasswordReset(ForgotPasswordRequest request) {
        String normalizedEmail = request.getEmail().trim().toLowerCase();

        User user = userRepository.findByEmailIgnoreCase(normalizedEmail)
                .orElseThrow(() -> new AppException(
                        HttpStatus.NOT_FOUND,
                        "Không tìm thấy tài khoản nào được đăng ký với email này"
                ));

        if (!user.isActive()) {
            throw new AppException(
                    HttpStatus.FORBIDDEN,
                    "Tài khoản của bạn đã bị khóa, vui lòng liên hệ quản trị viên"
            );
        }

        // Chống gửi spam liên tục trong vòng 60 giây
        tokenRepository.findTopByEmailIgnoreCaseAndUsedFalseOrderByCreatedAtDesc(normalizedEmail)
                .ifPresent(latest -> {
                    long secondsElapsed = Duration.between(latest.getCreatedAt(), LocalDateTime.now()).getSeconds();
                    if (secondsElapsed >= 0 && secondsElapsed < RESEND_COOLDOWN_SECONDS) {
                        long waitSeconds = RESEND_COOLDOWN_SECONDS - secondsElapsed;
                        throw new AppException(
                                HttpStatus.TOO_MANY_REQUESTS,
                                "Vui lòng đợi " + waitSeconds + " giây trước khi yêu cầu gửi lại mã mới"
                        );
                    }
                });

        // Vô hiệu hóa tất cả mã OTP cũ chưa sử dụng của email này
        List<PasswordResetToken> oldTokens = tokenRepository.findByEmailIgnoreCaseAndUsedFalse(normalizedEmail);
        if (!oldTokens.isEmpty()) {
            oldTokens.forEach(t -> t.setUsed(true));
            tokenRepository.saveAll(oldTokens);
        }

        // Tạo mã OTP 6 chữ số ngẫu nhiên và lưu dưới dạng băm BCrypt
        String otp = String.format("%06d", secureRandom.nextInt(1_000_000));
        PasswordResetToken resetToken = new PasswordResetToken();
        resetToken.setEmail(normalizedEmail);
        resetToken.setOtpHash(passwordEncoder.encode(otp));
        resetToken.setExpiresAt(LocalDateTime.now().plusMinutes(otpExpirationMinutes));
        resetToken.setUsed(false);
        resetToken.setAttempts(0);
        tokenRepository.save(resetToken);

        boolean sentViaSmtp = emailService.sendPasswordResetOtp(
                user.getEmail(),
                user.getFullName(),
                otp,
                otpExpirationMinutes
        );

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("email", user.getEmail());
        result.put("expiresInMinutes", otpExpirationMinutes);
        result.put("deliveryMode", sentViaSmtp ? "SMTP" : "LOG_ONLY");
        return result;
    }

    @Transactional(noRollbackFor = AppException.class)
    public void resetPassword(ResetPasswordRequest request) {
        String normalizedEmail = request.getEmail().trim().toLowerCase();
        String otp = request.getOtp().trim();

        User user = userRepository.findByEmailIgnoreCase(normalizedEmail)
                .orElseThrow(() -> new AppException(
                        HttpStatus.NOT_FOUND,
                        "Không tìm thấy tài khoản nào được đăng ký với email này"
                ));

        if (!user.isActive()) {
            throw new AppException(
                    HttpStatus.FORBIDDEN,
                    "Tài khoản của bạn đã bị khóa, vui lòng liên hệ quản trị viên"
            );
        }

        PasswordResetToken token = tokenRepository
                .findTopByEmailIgnoreCaseAndUsedFalseOrderByCreatedAtDesc(normalizedEmail)
                .orElseThrow(() -> new AppException(
                        HttpStatus.BAD_REQUEST,
                        "Mã xác nhận không tồn tại hoặc đã được sử dụng. Vui lòng yêu cầu gửi mã mới."
                ));

        if (token.getExpiresAt().isBefore(LocalDateTime.now())) {
            token.setUsed(true);
            tokenRepository.save(token);
            throw new AppException(
                    HttpStatus.BAD_REQUEST,
                    "Mã xác nhận đã hết hạn. Vui lòng yêu cầu gửi mã mới."
            );
        }

        if (token.getAttempts() >= MAX_ATTEMPTS) {
            token.setUsed(true);
            tokenRepository.save(token);
            throw new AppException(
                    HttpStatus.BAD_REQUEST,
                    "Bạn đã nhập sai mã quá " + MAX_ATTEMPTS + " lần. Vui lòng yêu cầu gửi mã mới."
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
                        "Mã xác nhận không chính xác. Bạn đã nhập sai quá " + MAX_ATTEMPTS + " lần, vui lòng yêu cầu gửi mã mới."
                );
            }
            tokenRepository.save(token);
            int remaining = MAX_ATTEMPTS - nextAttempts;
            throw new AppException(
                    HttpStatus.BAD_REQUEST,
                    "Mã xác nhận không chính xác (còn " + remaining + " lần thử)"
            );
        }

        // OTP hợp lệ: cập nhật mật khẩu mới và vô hiệu hóa token
        user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        userRepository.save(user);

        token.setUsed(true);
        tokenRepository.save(token);
    }
}
