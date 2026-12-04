package com.reservation.booking;

import com.reservation.booking.config.BookingProperties;
import com.reservation.booking.entity.Booking;
import com.reservation.booking.entity.BookingStatus;
import com.reservation.booking.exception.BookingNotConfirmableException;
import com.reservation.booking.repository.BookingRepository;
import com.reservation.booking.service.BookingExpirationService;
import com.reservation.booking.service.BookingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = {
        "spring.datasource.username=test",
        "spring.datasource.password=test",
        "spring.datasource.url=jdbc:postgresql://localhost:1/test",
})
@Import(TestcontainersConfiguration.class)
public class BookingExpirationServiceTest {


    @Autowired
    BookingExpirationService service;

    @Autowired
    BookingRepository repository;

    @Autowired
    BookingProperties properties;

    @Autowired
    BookingService bookingService;

    private Instant timeAfterTtl() {
        return Instant.now()
                .plus(properties.pendingTtl())
                .plus(1, ChronoUnit.MINUTES);
    }

    private Instant timeNow() {
        return Instant.now();
    }

    @BeforeEach
    void cleanDatabase() {
        repository.deleteAll();
    }

    private Booking booking(Long resourceId, BookingStatus status) {
        Booking booking = new Booking();
        booking.setResourceId(resourceId);
        booking.setUserId("New User");
        Instant time = Instant.parse("2027-01-15T00:00:00Z");
        booking.setStartTime(time.plus(10, ChronoUnit.HOURS));
        booking.setEndTime(time.plus(11, ChronoUnit.HOURS));
        booking.setStatus(status);
        return booking;
    }

    private Booking bookingPending() {
        Booking booking = new Booking();
        booking.setResourceId(11L);
        booking.setUserId("New User");
        Instant time = Instant.parse("2027-01-15T00:00:00Z");
        booking.setStartTime(time.plus(10, ChronoUnit.HOURS));
        booking.setEndTime(time.plus(11, ChronoUnit.HOURS));
        booking.setStatus(BookingStatus.PENDING);
        return booking;
    }

    @Test
    void expiresPendingBookingsOlderThanTtl() {
        // given + when
        Booking saved = repository.saveAndFlush(bookingPending());
        int expired = service.expirePendingBookings(timeAfterTtl());
        Booking updated = repository.findById(saved.getId()).orElseThrow();
        // then
        assertThat(expired).isEqualTo(1);
        assertThat(updated.getStatus()).isEqualTo(BookingStatus.EXPIRED);
        assertThat(updated.getUpdatedAt()).isAfter(saved.getUpdatedAt());
    }

    @Test
    void keepFreshBooking() {
        // given + when
        Booking saved = repository.saveAndFlush(bookingPending());
        int expired = service.expirePendingBookings(timeNow());
        Booking updated = repository.findById(saved.getId()).orElseThrow();
        // then
        assertThat(expired).isEqualTo(0);
        assertThat(updated.getStatus()).isEqualTo(BookingStatus.PENDING);

    }

    @ParameterizedTest
    @EnumSource(value = BookingStatus.class, names = "PENDING", mode = EnumSource.Mode.EXCLUDE)
    void ignoresConfirmedAndCancelledBookings(BookingStatus status) {
        // given
        Booking saved = repository.saveAndFlush(booking(11L, status));
        // when
        int expired = service.expirePendingBookings(timeAfterTtl());
        // then
        assertThat(expired).isEqualTo(0);
        assertThat(saved.getStatus()).isEqualTo(status);
    }

    @Test
    void keepFreshAndExpireOld() throws InterruptedException {
        // given + when
        Booking savedFirst = repository.saveAndFlush(bookingPending());
        Instant cut = Instant.now();
        Thread.sleep(50);
        Booking savedSecond = repository.saveAndFlush(booking(12L, BookingStatus.PENDING));
        Booking savedThird = repository.saveAndFlush(booking(13L, BookingStatus.PENDING));
        int expired = service.expirePendingBookings(cut.plus(properties.pendingTtl()));
        // then
        Booking first = repository.findById(savedFirst.getId()).orElseThrow();
        Booking second = repository.findById(savedSecond.getId()).orElseThrow();
        Booking third = repository.findById(savedThird.getId()).orElseThrow();
        assertThat(expired).isEqualTo(1);
        assertThat(first.getStatus()).isEqualTo(BookingStatus.EXPIRED);
        assertThat(second.getStatus()).isEqualTo(BookingStatus.PENDING);
        assertThat(third.getStatus()).isEqualTo(BookingStatus.PENDING);

    }

    @Test
    void allowsBookingSameSlotAfterExpiration() {
        // given
        repository.saveAndFlush(bookingPending());
        service.expirePendingBookings(timeAfterTtl());
        // when
        repository.saveAndFlush(bookingPending());
        // then
        assertThat(repository.findAll()).hasSize(2);
        assertThat(repository.findAll()).extracting(Booking::getStatus)
                .containsExactlyInAnyOrder(BookingStatus.PENDING, BookingStatus.EXPIRED);
    }

    @Test
    void throwWhenConfirmExpiredBooking() {
        // given
        Booking saved = repository.saveAndFlush(bookingPending());
        service.expirePendingBookings(timeAfterTtl());
        // when + then
        assertThatThrownBy(() -> bookingService.confirm(saved.getId()))
                .isInstanceOf(BookingNotConfirmableException.class)
                .hasMessageContaining(BookingStatus.EXPIRED.toString());
    }
}
