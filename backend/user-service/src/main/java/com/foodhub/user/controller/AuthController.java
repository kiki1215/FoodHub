package com.foodhub.user.controller;

import com.foodhub.user.dto.*;
import com.foodhub.user.service.EmailVerificationService;
import com.foodhub.user.service.PasswordResetService;
import com.foodhub.user.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
@Tag(name = "auth-controller", description = "Đăng ký xác minh email, đăng nhập và khôi phục mật khẩu qua email")
public class AuthController {

    private final UserService userService;
    private final PasswordResetService passwordResetService;
    private final EmailVerificationService emailVerificationService;

    public AuthController(UserService userService,
                          PasswordResetService passwordResetService,
                          EmailVerificationService emailVerificationService) {
        this.userService = userService;
        this.passwordResetService = passwordResetService;
        this.emailVerificationService = emailVerificationService;
    }

    @PostMapping("/register/send-otp")
    @Operation(summary = "Gửi mã xác minh OTP 6 chữ số về email trước khi hoàn tất đăng ký tài khoản")
    public ResponseEntity<ApiResponse<Map<String, Object>>> sendRegisterOtp(
            @Valid @RequestBody SendRegisterOtpRequest request) {
        Map<String, Object> result = emailVerificationService.sendRegistrationOtp(request);
        String msg = "SMTP".equals(result.get("deliveryMode"))
                ? "Mã xác minh email đã được gửi tới hộp thư của bạn. Vui lòng kiểm tra (kể cả mục Spam)."
                : "Mã xác minh email đã được tạo (chế độ thử nghiệm chưa cấu hình SMTP — xem mã trong log user-service).";
        return ResponseEntity.ok(ApiResponse.ok(msg, result));
    }

    @PostMapping("/register")
    @Operation(summary = "Xác minh mã OTP từ email và đăng ký tài khoản khách hàng (CUSTOMER) mới")
    public ResponseEntity<ApiResponse<UserResponse>> register(@Valid @RequestBody RegisterRequest request) {
        UserResponse created = userService.register(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Đăng ký tài khoản thành công", created));
    }

    @PostMapping("/login")
    @Operation(summary = "Đăng nhập bằng email và mật khẩu để nhận JWT Token")
    public ResponseEntity<ApiResponse<AuthResponse>> login(@Valid @RequestBody LoginRequest request) {
        AuthResponse authResponse = userService.login(request);
        return ResponseEntity.ok(ApiResponse.ok("Đăng nhập thành công", authResponse));
    }

    @PostMapping("/forgot-password")
    @Operation(summary = "Gửi mã xác nhận OTP 6 chữ số về email để khôi phục mật khẩu")
    public ResponseEntity<ApiResponse<Map<String, Object>>> forgotPassword(
            @Valid @RequestBody ForgotPasswordRequest request) {
        Map<String, Object> result = passwordResetService.requestPasswordReset(request);

        String msg = "SMTP".equals(result.get("deliveryMode"))
                ? "Mã xác nhận OTP đã được gửi tới email của bạn. Vui lòng kiểm tra hộp thư (kể cả mục Spam)."
                : "Mã xác nhận OTP đã được tạo (chế độ thử nghiệm chưa cấu hình SMTP — xem mã trong log user-service).";
        return ResponseEntity.ok(ApiResponse.ok(msg, result));
    }

    @PostMapping("/reset-password")
    @Operation(summary = "Xác thực mã OTP từ email và đặt lại mật khẩu mới")
    public ResponseEntity<ApiResponse<Void>> resetPassword(
            @Valid @RequestBody ResetPasswordRequest request) {
        passwordResetService.resetPassword(request);
        return ResponseEntity.ok(ApiResponse.ok("Đặt lại mật khẩu thành công. Bạn có thể đăng nhập bằng mật khẩu mới.", null));
    }
}
