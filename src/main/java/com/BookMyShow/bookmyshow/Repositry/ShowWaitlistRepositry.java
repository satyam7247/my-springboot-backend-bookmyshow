package com.BookMyShow.bookmyshow.Repositry;

import com.BookMyShow.bookmyshow.Entity.ShowWaitlistEntry;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ShowWaitlistRepositry extends JpaRepository<ShowWaitlistEntry, Long> {
    boolean existsByUserIdAndShowIdAndStatus(Long userId, Long showId, String status);
    List<ShowWaitlistEntry> findByUserIdOrderByCreatedAtDesc(Long userId);
    List<ShowWaitlistEntry> findByShowIdAndStatus(Long showId, String status);

    @Query("SELECT entry FROM ShowWaitlistEntry entry WHERE entry.show.id = :showId "
            + "AND entry.status = 'WAITING' AND entry.seatsRequested <= :availableSeats "
            + "ORDER BY entry.createdAt ASC")
    List<ShowWaitlistEntry> findOldestMatching(@Param("showId") Long showId,
                                               @Param("availableSeats") int availableSeats);
}
