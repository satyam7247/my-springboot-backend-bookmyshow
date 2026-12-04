package com.BookMyShow.bookmyshow.Entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "show_waitlist_entries")
@Getter
@Setter
@NoArgsConstructor
public class ShowWaitlistEntry {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private UserEntity user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "show_id", nullable = false)
    private Show show;

    @Column(name = "seats_requested", nullable = false)
    private int seatsRequested;

    @Column(name = "offered_seat_ids", length = 1000)
    private String offeredSeatIds;

    @Column(nullable = false)
    private String status = "WAITING";

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    private LocalDateTime notifiedAt;
}
