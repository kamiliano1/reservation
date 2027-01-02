package com.reservation.booking;

import com.reservation.booking.config.BookingProperties;
import com.reservation.booking.dto.ResourceDto;
import com.reservation.booking.entity.Booking;
import com.reservation.booking.entity.BookingStatus;
import com.reservation.booking.entity.ResourceType;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.stereotype.Component;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

@Component
public class Helper {

    @Autowired
    BookingProperties properties;

    public Booking booking(Long resourceId, BookingStatus status) {
        Booking booking = new Booking();
        booking.setResourceId(resourceId);
        booking.setUserId("New User");
        Instant time = Instant.parse("2029-01-01T00:00:00Z");
        booking.setStartTime(time.plus(10, ChronoUnit.HOURS));
        booking.setEndTime(time.plus(11, ChronoUnit.HOURS));
        booking.setStatus(status);
        return booking;
    }

    public SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor authenticated() {
        return jwt();
    }

    public Booking booking(Long resourceId, long startTime, long endTime, BookingStatus status) {
        Booking booking = new Booking();
        booking.setResourceId(resourceId);
        booking.setUserId("New User");
        Instant time = Instant.parse("2029-01-01T00:00:00Z");
        booking.setStartTime(time.plus(startTime, ChronoUnit.HOURS));
        booking.setEndTime(time.plus(endTime, ChronoUnit.HOURS));
        booking.setStatus(status);
        return booking;
    }

    public Booking booking(Long resourceId, long startTime, long endTime, String day, BookingStatus status) {
        Booking booking = new Booking();
        booking.setResourceId(resourceId);
        booking.setUserId("New User");
        Instant startDate = Instant.parse(day + "T00:00:00Z");
        booking.setStartTime(startDate.plus(startTime, ChronoUnit.HOURS));
        booking.setEndTime(startDate.plus(endTime, ChronoUnit.HOURS));
        booking.setStatus(status);
        return booking;
    }

    public Booking booking(Long resourceId, long startTime, long endTime, BookingStatus status, long addDays) {
        Booking booking = new Booking();
        booking.setResourceId(resourceId);
        booking.setUserId("New User");
        Instant time = Instant.parse("2029-01-01T00:00:00Z").plus(addDays, ChronoUnit.DAYS);
        booking.setStartTime(time.plus(startTime, ChronoUnit.HOURS));
        booking.setEndTime(time.plus(endTime, ChronoUnit.HOURS));
        booking.setStatus(status);
        return booking;
    }

    public Booking booking(String userId, Long resourceId, BookingStatus status) {
        Booking booking = new Booking();
        booking.setResourceId(resourceId);
        booking.setUserId(userId);
        Instant time = Instant.parse("2029-01-01T00:00:00Z");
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


    public ResourceDto resource() {
        return new ResourceDto(70L, "TennisCourt 1st",
                ResourceType.TENNIS_COURT,
                new BigDecimal("100.00"),
                LocalTime.of(8, 0),
                LocalTime.of(20, 0),
                "Europe/Warsaw");
    }

    public ResourceDto resource(Long id, int open, int close) {
        return new ResourceDto(id, "TennisCourt 1st",
                ResourceType.TENNIS_COURT,
                new BigDecimal("100.00"),
                LocalTime.of(open, 0),
                LocalTime.of(close, 0),
                "UTC");
    }

    public ResourceDto resource(Long id, int open, int close, String timezone) {
        return new ResourceDto(id, "TennisCourt 1st",
                ResourceType.TENNIS_COURT,
                new BigDecimal("100.00"),
                LocalTime.of(open, 0),
                LocalTime.of(close, 0),
                timezone);
    }
}
