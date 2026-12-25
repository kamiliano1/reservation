package com.reservation.booking.scheduler;

import com.reservation.booking.service.BookingExpirationService;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Component
@RequiredArgsConstructor
public class BookingExpirationJob {

    private final BookingExpirationService service;

    @Scheduled(fixedDelayString = "${booking.expiration-interval}")
    public void run() {
        
        service.expirePendingBookings(Instant.now());
    }
}
