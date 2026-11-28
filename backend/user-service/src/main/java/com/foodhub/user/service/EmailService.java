package com.foodhub.user.service;

import com.foodhub.user.exception.AppException;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import java.io.UnsupportedEncodingException;

@Service
public class EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailService.class);

    private final JavaMailSender mailSender;

    @Value("${spring.mail.username:}")
    private String mailUsername;

    @Value("${spring.mail.password:}")
    private String mailPassword;

    @Value("${app.mail.from:}")
    private String mailFrom;

    @Value("${app.mail.from-name:FOODHUB}")
    private String mailFromName;

    public EmailService(JavaMailSender mailSender) {
        this.mailSender = mailSender;
    }

    public boolean isSmtpConfigured() {
        return mailUsername != null && !mailUsername.isBlank()
                && mailPassword != null && !mailPassword.isBlank();
    }

    /**
     * Gửi email HTML chứa mã OTP đặt lại mật khẩu.
     *
     * @return true nếu đã gửi qua SMTP thật; false nếu đang ở chế độ ghi log (chưa cấu hình SMTP trong .env)
     */
    public boolean sendPasswordResetOtp(String toEmail, String fullName, String otp, int expirationMinutes) {
        if (!isSmtpConfigured()) {
            log.warn("==================================================================");
            log.warn("[FOODHUB MAIL - CHƯA CẤU HÌNH SMTP TRONG .env]");
            log.warn("Người nhận : {} ({})", fullName, toEmail);
            log.warn("Mã OTP     : {} (hiệu lực {} phút)", otp, expirationMinutes);
            log.warn("Hướng dẫn  : Cấu hình MAIL_USERNAME và MAIL_PASSWORD (App Password) trong file .env để gửi email thật.");
            log.warn("==================================================================");
            return false;
        }

        String fromAddress = (mailFrom != null && !mailFrom.isBlank()) ? mailFrom.trim() : mailUsername.trim();
        String safeName = (fullName != null && !fullName.isBlank()) ? fullName.trim() : "Quý khách";

        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(fromAddress, mailFromName);
            helper.setTo(toEmail);
            helper.setSubject("[FOODHUB] Mã xác nhận đặt lại mật khẩu");
            helper.setText(buildResetPasswordHtml(safeName, otp, expirationMinutes), true);

            mailSender.send(message);
            log.info("Đã gửi email mã OTP đặt lại mật khẩu tới {}", toEmail);
            return true;
        } catch (MailException | MessagingException | UnsupportedEncodingException ex) {
            log.error("Lỗi khi gửi email đặt lại mật khẩu tới {}: {}", toEmail, ex.getMessage(), ex);
            throw new AppException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "Không thể gửi email xác nhận lúc này. Vui lòng kiểm tra cấu hình SMTP hoặc thử lại sau."
            );
        }
    }

    /**
     * Gửi email HTML chứa mã OTP xác minh email khi đăng ký tài khoản mới.
     *
     * @return true nếu đã gửi qua SMTP thật; false nếu đang ở chế độ ghi log (chưa cấu hình SMTP trong .env)
     */
    public boolean sendRegisterVerificationOtp(String toEmail, String fullName, String otp, int expirationMinutes) {
        String safeName = (fullName != null && !fullName.isBlank()) ? fullName.trim() : "Quý khách";

        if (!isSmtpConfigured()) {
            log.warn("==================================================================");
            log.warn("[FOODHUB MAIL - XÁC MINH ĐĂNG KÝ - CHƯA CẤU HÌNH SMTP TRONG .env]");
            log.warn("Người nhận : {} ({})", safeName, toEmail);
            log.warn("Mã OTP     : {} (hiệu lực {} phút)", otp, expirationMinutes);
            log.warn("Hướng dẫn  : Cấu hình MAIL_USERNAME và MAIL_PASSWORD (App Password) trong file .env để gửi email thật.");
            log.warn("==================================================================");
            return false;
        }

        String fromAddress = (mailFrom != null && !mailFrom.isBlank()) ? mailFrom.trim() : mailUsername.trim();

        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(fromAddress, mailFromName);
            helper.setTo(toEmail);
            helper.setSubject("[FOODHUB] Mã xác minh email đăng ký tài khoản");
            helper.setText(buildRegisterVerificationHtml(safeName, otp, expirationMinutes), true);

            mailSender.send(message);
            log.info("Đã gửi email mã OTP xác minh đăng ký tới {}", toEmail);
            return true;
        } catch (MailException | MessagingException | UnsupportedEncodingException ex) {
            log.error("Lỗi khi gửi email xác minh đăng ký tới {}: {}", toEmail, ex.getMessage(), ex);
            throw new AppException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "Không thể gửi email xác minh lúc này. Vui lòng kiểm tra cấu hình SMTP hoặc thử lại sau."
            );
        }
    }

    private String buildRegisterVerificationHtml(String fullName, String otp, int expirationMinutes) {
        return """
                <!DOCTYPE html>
                <html lang="vi">
                <head>
                  <meta charset="UTF-8" />
                  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
                </head>
                <body style="margin:0;padding:0;background-color:#FFF7F0;font-family:Arial,Helvetica,sans-serif;color:#262626;">
                  <table width="100%%" cellpadding="0" cellspacing="0" style="padding:32px 16px;">
                    <tr>
                      <td align="center">
                        <table width="100%%" cellpadding="0" cellspacing="0" style="max-width:540px;background-color:#FFFFFF;border-radius:16px;overflow:hidden;box-shadow:0 6px 24px rgba(0,0,0,0.08);">
                          <tr>
                            <td style="background:linear-gradient(135deg,#F47721,#FF9847);padding:28px 32px;text-align:center;">
                              <h1 style="margin:0;color:#FFFFFF;font-size:26px;letter-spacing:1px;">FOODHUB</h1>
                              <p style="margin:6px 0 0;color:#FFF3E8;font-size:14px;">Chào mừng bạn gia nhập FOODHUB!</p>
                            </td>
                          </tr>
                          <tr>
                            <td style="padding:32px;">
                              <h2 style="margin:0 0 12px;font-size:20px;color:#262626;">Xác minh địa chỉ email của bạn</h2>
                              <p style="margin:0 0 16px;font-size:15px;line-height:1.6;color:#4B5563;">
                                Xin chào <strong>%s</strong>,
                              </p>
                              <p style="margin:0 0 20px;font-size:15px;line-height:1.6;color:#4B5563;">
                                Cảm ơn bạn đã đăng ký tài khoản tại FOODHUB. Vui lòng nhập mã xác minh OTP bên dưới để kích hoạt và hoàn tất đăng ký tài khoản của bạn:
                              </p>
                              <div style="margin:24px 0;padding:20px;background-color:#FFF7F0;border:2px dashed #F47721;border-radius:12px;text-align:center;">
                                <div style="font-size:12px;text-transform:uppercase;letter-spacing:1.5px;color:#9A3412;margin-bottom:8px;">
                                  Mã xác minh email
                                </div>
                                <div style="font-size:36px;font-weight:bold;letter-spacing:8px;color:#F47721;">
                                  %s
                                </div>
                              </div>
                              <p style="margin:0 0 12px;font-size:14px;line-height:1.6;color:#4B5563;">
                                Mã này có hiệu lực trong vòng <strong>%d phút</strong> và chỉ được sử dụng một lần duy nhất.
                              </p>
                              <p style="margin:0;font-size:13px;line-height:1.6;color:#6B7280;">
                                Nếu bạn không thực hiện đăng ký tài khoản FOODHUB, bạn có thể bỏ qua email này một cách an toàn.
                              </p>
                            </td>
                          </tr>
                          <tr>
                            <td style="background-color:#F9FAFB;padding:18px 32px;text-align:center;border-top:1px solid #F3F4F6;">
                              <p style="margin:0;font-size:12px;color:#9CA3AF;">
                                Email tự động từ hệ thống FOODHUB &bull; Vui lòng không trả lời email này.
                              </p>
                            </td>
                          </tr>
                        </table>
                      </td>
                    </tr>
                  </table>
                </body>
                </html>
                """.formatted(escapeHtml(fullName), otp, expirationMinutes);
    }

    private String buildResetPasswordHtml(String fullName, String otp, int expirationMinutes) {
        return """
                <!DOCTYPE html>
                <html lang="vi">
                <head>
                  <meta charset="UTF-8" />
                  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
                </head>
                <body style="margin:0;padding:0;background-color:#FFF7F0;font-family:Arial,Helvetica,sans-serif;color:#262626;">
                  <table width="100%%" cellpadding="0" cellspacing="0" style="padding:32px 16px;">
                    <tr>
                      <td align="center">
                        <table width="100%%" cellpadding="0" cellspacing="0" style="max-width:540px;background-color:#FFFFFF;border-radius:16px;overflow:hidden;box-shadow:0 6px 24px rgba(0,0,0,0.08);">
                          <tr>
                            <td style="background:linear-gradient(135deg,#F47721,#FF9847);padding:28px 32px;text-align:center;">
                              <h1 style="margin:0;color:#FFFFFF;font-size:26px;letter-spacing:1px;">FOODHUB</h1>
                              <p style="margin:6px 0 0;color:#FFF3E8;font-size:14px;">Đặt món ngon, giao siêu tốc!</p>
                            </td>
                          </tr>
                          <tr>
                            <td style="padding:32px;">
                              <h2 style="margin:0 0 12px;font-size:20px;color:#262626;">Yêu cầu đặt lại mật khẩu</h2>
                              <p style="margin:0 0 16px;font-size:15px;line-height:1.6;color:#4B5563;">
                                Xin chào <strong>%s</strong>,
                              </p>
                              <p style="margin:0 0 20px;font-size:15px;line-height:1.6;color:#4B5563;">
                                Chúng tôi vừa nhận được yêu cầu đặt lại mật khẩu cho tài khoản FOODHUB của bạn.
                                Vui lòng sử dụng mã xác nhận OTP bên dưới để hoàn tất việc tạo mật khẩu mới:
                              </p>
                              <div style="margin:24px 0;padding:20px;background-color:#FFF7F0;border:2px dashed #F47721;border-radius:12px;text-align:center;">
                                <div style="font-size:12px;text-transform:uppercase;letter-spacing:1.5px;color:#9A3412;margin-bottom:8px;">
                                  Mã xác nhận OTP của bạn
                                </div>
                                <div style="font-size:36px;font-weight:bold;letter-spacing:8px;color:#F47721;">
                                  %s
                                </div>
                              </div>
                              <p style="margin:0 0 12px;font-size:14px;line-height:1.6;color:#4B5563;">
                                Mã này có hiệu lực trong vòng <strong>%d phút</strong> và chỉ được sử dụng một lần duy nhất.
                              </p>
                              <p style="margin:0;font-size:13px;line-height:1.6;color:#6B7280;">
                                Nếu bạn không yêu cầu đặt lại mật khẩu, vui lòng bỏ qua email này. Không chia sẻ mã OTP với bất kỳ ai để đảm bảo an toàn cho tài khoản của bạn.
                              </p>
                            </td>
                          </tr>
                          <tr>
                            <td style="background-color:#F9FAFB;padding:18px 32px;text-align:center;border-top:1px solid #F3F4F6;">
                              <p style="margin:0;font-size:12px;color:#9CA3AF;">
                                Email tự động từ hệ thống FOODHUB &bull; Vui lòng không trả lời email này.
                              </p>
                            </td>
                          </tr>
                        </table>
                      </td>
                    </tr>
                  </table>
                </body>
                </html>
                """.formatted(escapeHtml(fullName), otp, expirationMinutes);
    }

    private String escapeHtml(String input) {
        return input
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }
}
