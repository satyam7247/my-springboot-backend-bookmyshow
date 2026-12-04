package com.BookMyShow.bookmyshow.controller;

import com.BookMyShow.bookmyshow.Service.ShowWaitlistService;
import com.BookMyShow.bookmyshow.dto.ShowWaitlistRequest;
import com.BookMyShow.bookmyshow.dto.ShowWaitlistResponse;
import com.BookMyShow.bookmyshow.security.AuthenticatedUser;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/waitlist")
@RequiredArgsConstructor
public class ShowWaitlistController {
    private final ShowWaitlistService waitlistService;

    @PostMapping
    public ResponseEntity<ShowWaitlistResponse> join(@AuthenticationPrincipal AuthenticatedUser user,
                                                       @RequestBody ShowWaitlistRequest request) {
        requireUser(user);
        return ResponseEntity.status(HttpStatus.CREATED).body(waitlistService.join(user.id(), request));
    }

    @GetMapping("/mine")
    public ResponseEntity<List<ShowWaitlistResponse>> mine(@AuthenticationPrincipal AuthenticatedUser user) {
        requireUser(user);
        return ResponseEntity.ok(waitlistService.getMine(user.id()));
    }

    private void requireUser(AuthenticatedUser user) {
        if (user == null || "ADMIN".equalsIgnoreCase(user.role())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "A customer account is required");
        }
    }
}
