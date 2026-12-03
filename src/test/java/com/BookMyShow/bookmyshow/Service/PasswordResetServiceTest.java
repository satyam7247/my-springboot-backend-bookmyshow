package com.BookMyShow.bookmyshow.Service;

import com.BookMyShow.bookmyshow.Entity.PasswordResetOtp;
import com.BookMyShow.bookmyshow.Entity.UserEntity;
import com.BookMyShow.bookmyshow.Repositry.AuthSessionRepositry;
import com.BookMyShow.bookmyshow.Repositry.PasswordResetOtpRepositry;
import com.BookMyShow.bookmyshow.Repositry.UserRepositry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PasswordResetServiceTest {
    private UserRepositry users;
    private PasswordResetOtpRepositry otps;
    private AuthSessionRepositry sessions;
    private PasswordEncoder passwordEncoder;
    private PasswordResetService service;

    @BeforeEach
    void setUp() {
        users = mock(UserRepositry.class);
        otps = mock(PasswordResetOtpRepositry.class);
        sessions = mock(AuthSessionRepositry.class);
        passwordEncoder = mock(PasswordEncoder.class);
        service = new PasswordResetService(users, otps, sessions, passwordEncoder, JsonMapper.builder().build());
    }

    @Test
    void validOtpChangesPasswordDeletesOtpAndRevokesSessions() {
        PasswordResetOtp otp = otp(Instant.now().plusSeconds(300));
        UserEntity user = UserEntity.builder().id(42L).email("user@example.com").build();
        when(otps.findByEmailForUpdate("user@example.com")).thenReturn(Optional.of(otp));
        when(passwordEncoder.matches("123456", "hashed-otp")).thenReturn(true);
        when(users.findByEmailIgnoreCase("user@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.encode("new-password")).thenReturn("encoded-password");

        assertTrue(service.resetPassword("USER@example.com", "123456", "new-password"));

        assertEquals("encoded-password", user.getPassword());
        verify(users).save(user);
        verify(otps).delete(otp);
        verify(sessions).deleteByUserId(42L);
    }

    @Test
    void incorrectOtpIncrementsAttemptsWithoutChangingPassword() {
        PasswordResetOtp otp = otp(Instant.now().plusSeconds(300));
        when(otps.findByEmailForUpdate("user@example.com")).thenReturn(Optional.of(otp));
        when(passwordEncoder.matches("654321", "hashed-otp")).thenReturn(false);

        assertFalse(service.resetPassword("user@example.com", "654321", "new-password"));

        assertEquals(1, otp.getFailedAttempts());
        verify(otps).save(otp);
        verify(otps, never()).delete(otp);
        verify(users, never()).save(org.mockito.ArgumentMatchers.any(UserEntity.class));
        verify(sessions, never()).deleteByUserId(org.mockito.ArgumentMatchers.anyLong());
    }

    @Test
    void expiredOtpIsDeletedAndCannotChangePassword() {
        PasswordResetOtp otp = otp(Instant.now().minusSeconds(1));
        when(otps.findByEmailForUpdate("user@example.com")).thenReturn(Optional.of(otp));

        assertFalse(service.resetPassword("user@example.com", "123456", "new-password"));

        verify(otps).delete(otp);
        verify(users, never()).save(org.mockito.ArgumentMatchers.any(UserEntity.class));
    }

    private PasswordResetOtp otp(Instant expiresAt) {
        return PasswordResetOtp.builder()
                .id(1L)
                .email("user@example.com")
                .otpHash("hashed-otp")
                .expiresAt(expiresAt)
                .lastSentAt(Instant.now())
                .windowStartedAt(Instant.now())
                .sendsInWindow(1)
                .failedAttempts(0)
                .build();
    }
}