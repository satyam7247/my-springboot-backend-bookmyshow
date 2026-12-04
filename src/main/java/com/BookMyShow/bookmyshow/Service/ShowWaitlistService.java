package com.BookMyShow.bookmyshow.Service;

import com.BookMyShow.bookmyshow.Entity.ShowWaitlistEntry;
import com.BookMyShow.bookmyshow.Repositry.ShowWaitlistRepositry;
import com.BookMyShow.bookmyshow.dto.ShowWaitlistRequest;
import com.BookMyShow.bookmyshow.dto.ShowWaitlistResponse;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ShowWaitlistService {
    private final ShowWaitlistRepositry waitlistRepositry;
    private final UserService userService;
    private final ShowService showService;

    @Transactional
    public ShowWaitlistResponse join(Long userId, ShowWaitlistRequest request) {
        if (request == null || request.showId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Show is required");
        }
        int seats = request.seatsRequested() == null ? 1 : request.seatsRequested();
        if (seats < 1 || seats > 10) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose between 1 and 10 seats");
        }
        if (waitlistRepositry.existsByUserIdAndShowIdAndStatus(userId, request.showId(), "WAITING")) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "You are already on this show's waitlist");
        }
        var entry = new ShowWaitlistEntry();
        entry.setUser(userService.getUserById(userId));
        entry.setShow(showService.getShowById(request.showId()));
        entry.setSeatsRequested(seats);
        return ShowWaitlistResponse.from(waitlistRepositry.save(entry));
    }

    @Transactional
    public List<ShowWaitlistResponse> getMine(Long userId) {
        return waitlistRepositry.findByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(ShowWaitlistResponse::from).toList();
    }

    @Transactional
    public void notifyOldestMatching(Long showId, int availableSeats) {
        if (availableSeats < 1) return;
        var candidates = waitlistRepositry.findOldestMatching(showId, availableSeats);
        if (candidates.isEmpty()) return;
        ShowWaitlistEntry entry = candidates.get(0);
        entry.setStatus("NOTIFIED");
        entry.setNotifiedAt(LocalDateTime.now());
        waitlistRepositry.save(entry);
    }
}
