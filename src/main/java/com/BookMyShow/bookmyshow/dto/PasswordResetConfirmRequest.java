package com.BookMyShow.bookmyshow.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class PasswordResetConfirmRequest {
    private String email;
    private String otp;
    private String newPassword;
}