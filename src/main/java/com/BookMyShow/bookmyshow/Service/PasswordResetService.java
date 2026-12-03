package com.BookMyShow.bookmyshow.Service;

import com.BookMyShow.bookmyshow.Entity.PasswordResetOtp;
import com.BookMyShow.bookmyshow.Entity.UserEntity;
import com.BookMyShow.bookmyshow.Repositry.AuthSessionRepositry;
import com.BookMyShow.bookmyshow.Repositry.PasswordResetOtpRepositry;
import com.BookMyShow.bookmyshow.Repositry.UserRepositry;
import tools.jackson.databind.json.JsonMapper;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class PasswordResetService {
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
    private static final Pattern OTP_PATTERN = Pattern.compile("^[0-9]{6}$");
    private static final int OTP_TTL_MINUTES = 10;
    private static final int RESEND_COOLDOWN_SECONDS = 60;
    private static final int MAX_EMAILS_PER_HOUR = 5;
    private static final int MAX_OTP_ATTEMPTS = 5;
    private static final URI BREVO_SEND_EMAIL_URI = URI.create("https://api.brevo.com/v3/smtp/email");
    private static final HttpClient HTTP_CLIENT = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    private final UserRepositry userRepositry;
    private final PasswordResetOtpRepositry otpRepositry;
    private final AuthSessionRepositry authSessionRepositry;
    private final PasswordEncoder passwordEncoder;
    private final JsonMapper objectMapper;

    @Value("${brevo.api-key:}")
    private String brevoApiKey;
    @Value("${app.mail.from:}")
    private String mailFrom;
    @Value("${app.mail.from-name:BookMyShow}")
    private String mailFromName;

    @Transactional
    public void requestOtp(String requestedEmail) {
        if (requestedEmail == null || requestedEmail.isBlank()) return;
        String email = requestedEmail.trim().toLowerCase(Locale.ROOT);
        if (email.length() > 254 || !EMAIL_PATTERN.matcher(email).matches()) return;
        UserEntity user = userRepositry.findByEmailIgnoreCase(email).orElse(null);
        if (user == null) return;

        Instant now = Instant.now();
        PasswordResetOtp resetOtp = otpRepositry.findByEmailForUpdate(email)
                .orElseGet(() -> PasswordResetOtp.builder().email(email).windowStartedAt(now)
                        .sendsInWindow(0).failedAttempts(0).build());
        if (resetOtp.getLastSentAt() != null
                && now.isBefore(resetOtp.getLastSentAt().plusSeconds(RESEND_COOLDOWN_SECONDS))) return;
        if (resetOtp.getWindowStartedAt() == null
                || !now.isBefore(resetOtp.getWindowStartedAt().plusSeconds(3600))) {
            resetOtp.setWindowStartedAt(now);
            resetOtp.setSendsInWindow(0);
        }
        if (resetOtp.getSendsInWindow() >= MAX_EMAILS_PER_HOUR) return;
        ensureMailConfigured();

        String otp = String.format(Locale.ROOT, "%06d", SECURE_RANDOM.nextInt(1_000_000));
        resetOtp.setOtpHash(passwordEncoder.encode(otp));
        resetOtp.setExpiresAt(now.plusSeconds(OTP_TTL_MINUTES * 60L));
        resetOtp.setLastSentAt(now);
        resetOtp.setSendsInWindow(resetOtp.getSendsInWindow() + 1);
        resetOtp.setFailedAttempts(0);
        otpRepositry.save(resetOtp);

        String messageText = "Hello " + user.getName() + ",\n\n"
                + "Your password reset code is: " + otp + "\n\n"
                + "This code expires in " + OTP_TTL_MINUTES + " minutes and can only be used once. "
                + "If you did not request a password reset, you can ignore this email.\n\n"
                + "BookMyShow Support";
        try {
            Map<String, Object> payload = Map.of(
                    "sender", Map.of("name", mailFromName, "email", mailFrom),
                    "to", List.of(Map.of("email", user.getEmail())),
                    "subject", "Your BookMyShow password reset code",
                    "textContent", messageText);
            String requestBody;
            try {
                requestBody = objectMapper.writeValueAsString(payload);
            } catch (Exception error) {
                throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                        "Password reset email could not be prepared.", error);
            }
            HttpRequest request = HttpRequest.newBuilder(BREVO_SEND_EMAIL_URI)
                    .timeout(Duration.ofSeconds(20))
                    .header("api-key", brevoApiKey)
                    .header("accept", "application/json")
                    .header("content-type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(requestBody))
                    .build();
            HttpResponse<String> response = HTTP_CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300)
                throw new IOException("Brevo email API returned HTTP " + response.statusCode());
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw emailUnavailable(error);
        } catch (IOException error) {
            throw emailUnavailable(error);
        }
    }

    @Transactional
    public boolean resetPassword(String requestedEmail, String otp, String newPassword) {
        if (requestedEmail == null || otp == null || newPassword == null) return false;
        String email = requestedEmail.trim().toLowerCase(Locale.ROOT);
        if (email.length() > 254 || !EMAIL_PATTERN.matcher(email).matches()
                || !OTP_PATTERN.matcher(otp.trim()).matches()) return false;
        int passwordBytes = newPassword.getBytes(StandardCharsets.UTF_8).length;
        if (newPassword.length() < 8 || passwordBytes > 72)
            throw new IllegalArgumentException("Password must be at least 8 characters and no more than 72 UTF-8 bytes");

        PasswordResetOtp resetOtp = otpRepositry.findByEmailForUpdate(email).orElse(null);
        if (resetOtp == null) return false;
        Instant now = Instant.now();
        if (resetOtp.getExpiresAt() == null || !now.isBefore(resetOtp.getExpiresAt())
                || resetOtp.getFailedAttempts() >= MAX_OTP_ATTEMPTS) {
            otpRepositry.delete(resetOtp);
            return false;
        }
        if (!passwordEncoder.matches(otp.trim(), resetOtp.getOtpHash())) {
            resetOtp.setFailedAttempts(resetOtp.getFailedAttempts() + 1);
            if (resetOtp.getFailedAttempts() >= MAX_OTP_ATTEMPTS) otpRepositry.delete(resetOtp);
            else otpRepositry.save(resetOtp);
            return false;
        }
        UserEntity user = userRepositry.findByEmailIgnoreCase(email).orElse(null);
        if (user == null) {
            otpRepositry.delete(resetOtp);
            return false;
        }
        user.setPassword(passwordEncoder.encode(newPassword));
        userRepositry.save(user);
        otpRepositry.delete(resetOtp);
        authSessionRepositry.deleteByUserId(user.getId());
        return true;
    }

    private ResponseStatusException emailUnavailable(Exception error) {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "Password reset email could not be sent. Please try again later.", error);
    }

    private void ensureMailConfigured() {
        if (brevoApiKey == null || brevoApiKey.isBlank() || mailFrom == null || mailFrom.isBlank())
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Password reset email is not configured on the backend");
    }
}
