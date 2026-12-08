package com.reservation.booking;

import com.reservation.booking.config.BookingProperties;
import com.reservation.booking.entity.Booking;
import com.reservation.booking.entity.BookingStatus;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Component
public class Helper {

    @Autowired
    BookingProperties properties;

    public Booking booking(Long resourceId, BookingStatus status) {
        Booking booking = new Booking();
        booking.setResourceId(resourceId);
        booking.setUserId("New User");
        Instant time = Instant.parse("2027-01-15T00:00:00Z");
        booking.setStartTime(time.plus(10, ChronoUnit.HOURS));
        booking.setEndTime(time.plus(11, ChronoUnit.HOURS));
        booking.setStatus(status);
        return booking;
    }

    public Instant timeAfterTtl() {
        return Instant.now()
                .plus(properties.pendingTtl())
                .plus(1, ChronoUnit.MINUTES);
    }

    public Duration pendingTtl() {
        return properties.pendingTtl();
    }

}
