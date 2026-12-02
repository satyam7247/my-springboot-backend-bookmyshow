package com.BookMyShow.bookmyshow.Repositry;

import com.BookMyShow.bookmyshow.Entity.PasswordResetOtp;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface PasswordResetOtpRepositry extends JpaRepository<PasswordResetOtp, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select resetOtp from PasswordResetOtp resetOtp where resetOtp.email = :email")
    Optional<PasswordResetOtp> findByEmailForUpdate(@Param("email") String email);

    void deleteByEmail(String email);
}