package com.BookMyShow.bookmyshow.Service;

import com.BookMyShow.bookmyshow.Entity.ShowWaitlistEntry;
import com.BookMyShow.bookmyshow.Repositry.BookingRepositry;
import com.BookMyShow.bookmyshow.Repositry.ShowWaitlistRepositry;
import com.BookMyShow.bookmyshow.dto.ShowWaitlistRequest;
import com.BookMyShow.bookmyshow.dto.ShowWaitlistResponse;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class ShowWaitlistService {
    private final ShowWaitlistRepositry waitlistRepositry;
    private final BookingRepositry bookingRepositry;
    private final UserService userService;
    private final ShowService showService;
    private final WaitlistEmailService emailService;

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
        List<ShowWaitlistEntry> entries = waitlistRepositry.findByUserIdOrderByCreatedAtDesc(userId);
        for (ShowWaitlistEntry entry : entries) {
            if (!"NOTIFIED".equals(entry.getStatus())) continue;
            Set<Long> bookedIds = new HashSet<>(bookingRepositry.findBookedSeatIdsByShowId(entry.getShow().getId()));
            Set<Long> offeredIds = parseSeatIds(entry.getOfferedSeatIds());
            boolean offerWasTaken;
            offerWasTaken = offeredIds.isEmpty() || offeredIds.stream().anyMatch(bookedIds::contains);
            if (offerWasTaken) markOfferUnavailable(entry);
        }
        return entries.stream().map(ShowWaitlistResponse::from).toList();
    }

    @Transactional
    public void notifyOldestMatching(Long showId, List<Long> releasedSeatIds) {
        if (showId == null || releasedSeatIds == null || releasedSeatIds.isEmpty()) return;
        Set<Long> bookedIds = new HashSet<>(bookingRepositry.findBookedSeatIdsByShowId(showId));
        List<Long> stillAvailable = releasedSeatIds.stream().filter(id -> id != null && !bookedIds.contains(id))
                .distinct().toList();
        if (stillAvailable.isEmpty()) return;
        var candidates = waitlistRepositry.findOldestMatching(showId, stillAvailable.size());
        if (candidates.isEmpty()) return;
        ShowWaitlistEntry entry = candidates.get(0);
        entry.setStatus("NOTIFIED");
        entry.setOfferedSeatIds(stillAvailable.stream().limit(entry.getSeatsRequested())
                .map(String::valueOf).collect(java.util.stream.Collectors.joining(",")));
        entry.setNotifiedAt(LocalDateTime.now());
        waitlistRepositry.saveAndFlush(entry);
        emailService.sendAvailability(entry);
    }

    @Transactional
    public void expireOffersTakenBy(Long showId, List<Long> newlyBookedSeatIds) {
        if (showId == null || newlyBookedSeatIds == null || newlyBookedSeatIds.isEmpty()) return;
        Set<Long> bookedIds = new HashSet<>(newlyBookedSeatIds);
        for (ShowWaitlistEntry entry : waitlistRepositry.findByShowIdAndStatus(showId, "NOTIFIED")) {
            Set<Long> offeredIds = parseSeatIds(entry.getOfferedSeatIds());
            if (offeredIds.isEmpty() || offeredIds.stream().anyMatch(bookedIds::contains)) {
                markOfferUnavailable(entry);
            }
        }
    }

    private void markOfferUnavailable(ShowWaitlistEntry entry) {
        entry.setStatus("UNAVAILABLE");
        waitlistRepositry.saveAndFlush(entry);
        emailService.sendOfferUnavailable(entry);
    }

    private Set<Long> parseSeatIds(String value) {
        if (value == null || value.isBlank()) return Set.of();
        Set<Long> ids = new HashSet<>();
        for (String part : value.split(",")) {
            try {
                ids.add(Long.parseLong(part.trim()));
            } catch (NumberFormatException ignored) {
                // Ignore malformed IDs from legacy or manually edited rows.
            }
        }
        return ids;
    }
}
