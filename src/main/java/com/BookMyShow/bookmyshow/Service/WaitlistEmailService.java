package com.BookMyShow.bookmyshow.Service;

import com.BookMyShow.bookmyshow.Entity.ShowWaitlistEntry;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class WaitlistEmailService {
    private static final Logger log = LoggerFactory.getLogger(WaitlistEmailService.class);
    private static final URI BREVO_SEND_EMAIL_URI = URI.create("https://api.brevo.com/v3/smtp/email");
    private static final HttpClient HTTP_CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5)).build();

    private final JsonMapper objectMapper;
    private final ApplicationEventPublisher eventPublisher;

    @Value("${brevo.api-key:}")
    private String brevoApiKey;
    @Value("${app.mail.from:}")
    private String mailFrom;
    @Value("${app.mail.from-name:BookMyShow}")
    private String mailFromName;
    @Value("${app.frontend-url:https://book-my-show-frontend-liart.vercel.app}")
    private String frontendUrl;

    public void sendAvailability(ShowWaitlistEntry entry) {
        publish(entry, true);
    }

    public void sendOfferUnavailable(ShowWaitlistEntry entry) {
        publish(entry, false);
    }

    private void publish(ShowWaitlistEntry entry, boolean available) {
        String email = entry.getUser() == null ? null : entry.getUser().getEmail();
        String recipientName = entry.getUser() == null ? "Customer" : entry.getUser().getName();
        var show = entry.getShow();
        var movie = show == null ? null : show.getMovie();
        eventPublisher.publishEvent(new WaitlistMailEvent(email, recipientName,
                movie == null ? "your movie" : movie.getTitle(), movie == null ? null : movie.getId(),
                show == null ? "" : String.valueOf(show.getShowDate()),
                show == null ? "" : String.valueOf(show.getStartTime()),
                entry.getSeatsRequested(), available, entry.getId()));
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void deliver(WaitlistMailEvent event) {
        String email = event.email();
        if (email == null || email.isBlank() || brevoApiKey == null || brevoApiKey.isBlank()
                || mailFrom == null || mailFrom.isBlank()) {
            log.warn("Waitlist email not sent because mail settings or recipient are missing (entry id {})", event.entryId());
            return;
        }

        String showUrl = frontendUrl.replaceAll("/$", "") + "/pages/movie-detail.html?id="
                + (event.movieId() == null ? "" : event.movieId());
        String subject = event.available() ? "Seats are available for " + event.movieTitle() : "Waitlist seats are no longer available";
        String message = event.available()
                ? "Hello " + event.recipientName() + ",\n\n"
                    + event.seatsRequested() + " seat(s) are now available for " + event.movieTitle() + ".\n"
                    + "Show: " + event.showDate() + " at " + event.startTime() + ".\n"
                    + "Seats are not reserved and can be booked by another customer. Please choose seats promptly: "
                    + showUrl + "\n\nBookMyShow"
                : "Hello " + event.recipientName() + ",\n\n"
                    + "The seats previously offered for " + event.movieTitle() + " have now been booked by another customer. "
                    + "They are no longer available. You can check the show for other seats: " + showUrl
                    + "\n\nBookMyShow";

        try {
            String body = objectMapper.writeValueAsString(Map.of(
                    "sender", Map.of("name", mailFromName, "email", mailFrom),
                    "to", List.of(Map.of("email", email)),
                    "subject", subject,
                    "textContent", message));
            HttpRequest request = HttpRequest.newBuilder(BREVO_SEND_EMAIL_URI)
                    .timeout(Duration.ofSeconds(10))
                    .header("api-key", brevoApiKey)
                    .header("accept", "application/json")
                    .header("content-type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();
            HttpResponse<String> response = HTTP_CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                log.warn("Brevo rejected waitlist email with HTTP {} for entry {}", response.statusCode(), event.entryId());
            }
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            log.warn("Waitlist email was interrupted for entry {}", event.entryId());
        } catch (Exception error) {
            log.warn("Waitlist email could not be sent for entry {}: {}", event.entryId(), error.getMessage());
        }
    }

    public record WaitlistMailEvent(String email, String recipientName, String movieTitle, Long movieId,
                                    String showDate, String startTime, int seatsRequested,
                                    boolean available, Long entryId) {}
}
