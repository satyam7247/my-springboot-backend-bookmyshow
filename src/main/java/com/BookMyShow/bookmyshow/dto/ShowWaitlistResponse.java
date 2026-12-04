package com.BookMyShow.bookmyshow.dto;

import com.BookMyShow.bookmyshow.Entity.ShowWaitlistEntry;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

public record ShowWaitlistResponse(Long id, Long showId, Long movieId, String movieTitle, String theater,
                                   String screen, LocalDate showDate, LocalTime startTime,
                                   int seatsRequested, String status, LocalDateTime createdAt,
                                   LocalDateTime notifiedAt) {
    public static ShowWaitlistResponse from(ShowWaitlistEntry entry) {
        var show = entry.getShow();
        var screen = show.getScreen();
        var theater = screen == null ? null : screen.getTheater();
        return new ShowWaitlistResponse(entry.getId(), show.getId(),
                show.getMovie() == null ? null : show.getMovie().getId(),
                show.getMovie() == null ? "Movie" : show.getMovie().getTitle(),
                theater == null ? "Cinema" : theater.getName(),
                screen == null ? "Screen" : screen.getName(), show.getShowDate(),
                show.getStartTime(), entry.getSeatsRequested(), entry.getStatus(),
                entry.getCreatedAt(), entry.getNotifiedAt());
    }
}
