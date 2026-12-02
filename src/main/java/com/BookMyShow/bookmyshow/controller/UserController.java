package com.BookMyShow.bookmyshow.controller;

import com.BookMyShow.bookmyshow.Service.UserService;
import com.BookMyShow.bookmyshow.Service.AuthSessionService;
import com.BookMyShow.bookmyshow.Service.PasswordResetService;
import com.BookMyShow.bookmyshow.Entity.UserEntity;
import com.BookMyShow.bookmyshow.security.AuthenticatedUser;
import com.BookMyShow.bookmyshow.dto.AuthResponse;
import com.BookMyShow.bookmyshow.dto.LoginRequest;
import com.BookMyShow.bookmyshow.dto.UserRequest;
import com.BookMyShow.bookmyshow.dto.UserResponse;
import com.BookMyShow.bookmyshow.dto.PasswordResetRequest;
import com.BookMyShow.bookmyshow.dto.PasswordResetConfirmRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;
    private final AuthSessionService authSessionService;
    private final PasswordResetService passwordResetService;

    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@RequestBody UserRequest request) {
        UserEntity user = userService.register(request);
        return ResponseEntity.ok(AuthResponse.from(user, authSessionService.createSession(user)));
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@RequestBody LoginRequest request) {
        UserEntity user = userService.login(request);
        return ResponseEntity.ok(AuthResponse.from(user, authSessionService.createSession(user)));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false)
                                       String authorization) {
        if (authorization != null && authorization.regionMatches(true, 0, "Bearer ", 0, 7)) {
            authSessionService.invalidate(authorization.substring(7).trim());
        }
        return ResponseEntity.noContent().build();
    }

    @GetMapping
    public ResponseEntity<List<UserResponse>> getAllUsers() {
        return ResponseEntity.ok(userService.getAllUser().stream().map(UserResponse::from).toList());
    }

    @GetMapping("/{id}")
    public ResponseEntity<UserResponse> getUserById(@PathVariable Long id,
                                                    @AuthenticationPrincipal AuthenticatedUser currentUser) {
        requireSelfOrAdmin(id, currentUser);
        return ResponseEntity.ok(UserResponse.from(userService.getUserById(id)));
    }

    @PutMapping("/{id}")
    public ResponseEntity<UserResponse> updateProfile(@PathVariable Long id,
                                                      @RequestBody UserRequest request,
                                                      @AuthenticationPrincipal AuthenticatedUser currentUser) {
        requireSelfOrAdmin(id, currentUser);
        return ResponseEntity.ok(UserResponse.from(userService.updateProfile(id, request)));
    }

    @PostMapping("/password-reset/request")
    public ResponseEntity<Map<String, String>> requestPasswordReset(@RequestBody PasswordResetRequest request) {
        passwordResetService.requestOtp(request == null ? null : request.getEmail());
        return ResponseEntity.ok(Map.of("message", "If an account exists for that email, an OTP has been sent."));
    }

    @PostMapping("/password-reset/confirm")
    public ResponseEntity<Map<String, String>> confirmPasswordReset(@RequestBody PasswordResetConfirmRequest request) {
        boolean reset = passwordResetService.resetPassword(
                request == null ? null : request.getEmail(),
                request == null ? null : request.getOtp(),
                request == null ? null : request.getNewPassword()
        );
        if (!reset) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The OTP is invalid or expired");
        }
        return ResponseEntity.ok(Map.of("message", "Password reset successfully. Please sign in again."));
    }
    private void requireSelfOrAdmin(Long id, AuthenticatedUser currentUser) {
        if (currentUser == null || (!currentUser.id().equals(id) && !"ADMIN".equalsIgnoreCase(currentUser.role()))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You cannot access another user's profile");
        }
    }
}
