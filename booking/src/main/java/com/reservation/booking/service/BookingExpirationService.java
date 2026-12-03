package com.reservation.booking.service;

import com.reservation.booking.config.BookingProperties;
import com.reservation.booking.entity.BookingStatus;
import com.reservation.booking.repository.BookingRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Service
@Slf4j
@RequiredArgsConstructor
public class BookingExpirationService {
    private final BookingProperties bookingProperties;
    private final BookingRepository repository;

    @Transactional
    public int expirePendingBookings(Instant now) {
        Instant threshold = now
                .minus(bookingProperties.pendingTtl());
        int expired = repository.changeStatusOfCreatedBefore(
                BookingStatus.EXPIRED,
                now,
                BookingStatus.PENDING,
                threshold
        );
        if (expired > 0) {
            log.info("Expired {} pending bookings", expired);
        }
        return expired;
    }
}
