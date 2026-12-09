package com.reservation.booking;

import com.reservation.booking.dto.BookingResponse;
import com.reservation.booking.entity.Booking;
import com.reservation.booking.entity.BookingStatus;
import com.reservation.booking.repository.BookingRepository;
import com.reservation.booking.service.BookingExpirationService;
import com.reservation.booking.service.BookingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.OptimisticLockingFailureException;


import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = {
        "spring.datasource.username=test",
        "spring.datasource.password=test",
        "spring.datasource.url=jdbc:postgresql://localhost:1/test",
})
@Import(TestcontainersConfiguration.class)
public class BookingOptimisticLockingTest {

    @Autowired
    BookingExpirationService service;

    @Autowired
    BookingRepository repository;

    @Autowired
    Helper helper;

    @BeforeEach
    void cleanDatabase() {
        repository.deleteAll();
    }

    @Autowired
    BookingService bookingService;

    @Test
    void rejectsUpdateOfStaleCopy() {
        // given
        Booking saved = repository.saveAndFlush(helper.booking(1L, BookingStatus.PENDING));
        Long id = saved.getId();
        Booking firstBooking = repository.findById(id).orElseThrow();
        Booking secondBooking = repository.findById(id).orElseThrow();
        // when
        firstBooking.setStatus(BookingStatus.CONFIRMED);
        secondBooking.setStatus(BookingStatus.CANCELLED);
        repository.saveAndFlush(firstBooking);
        // then
        assertThatThrownBy(() -> repository.saveAndFlush(secondBooking))
                .isInstanceOf(OptimisticLockingFailureException.class);
        Booking afterExpiration = repository.findById(id).orElseThrow();
        assertThat(afterExpiration.getVersion()).isEqualTo(1);
        assertThat(afterExpiration.getStatus()).isEqualTo(BookingStatus.CONFIRMED);
    }

    @Test
    void rejectsConfirmOfStaleCopyAfterExpiration() {
        // given
        Booking saved = repository.saveAndFlush(helper.booking(1L, BookingStatus.PENDING));

        Long id = saved.getId();
        Booking updated = repository.findById(id).orElseThrow();
        updated.setStatus(BookingStatus.CONFIRMED);
        // when
        service.expirePendingBookings(helper.timeAfterTtl());
        // then
        assertThatThrownBy(() -> repository.saveAndFlush(updated))
                .isInstanceOf(OptimisticLockingFailureException.class);
        Booking afterExpiration = repository.findById(id).orElseThrow();
        assertThat(afterExpiration.getStatus()).isEqualTo(BookingStatus.EXPIRED);
    }

    @Test
    void increaseVersionOnConfirm() {
        // given
        Booking saved = repository.saveAndFlush(helper.booking(1L, BookingStatus.PENDING));

        Long id = saved.getId();
        Booking created = repository.findById(id).orElseThrow();
        long versionBefore = created.getVersion();
        // when
        bookingService.confirm(id);
        Booking confirmed = repository.findById(id).orElseThrow();
        // then
        assertThat(versionBefore).isEqualTo(0);
        assertThat(confirmed.getVersion()).isEqualTo(1);

    }

    @Test
    void onlyOneOfConcurrentConfirmsSucceeds() throws ExecutionException, InterruptedException, TimeoutException {
        // given
        Booking saved = repository.saveAndFlush(helper.booking(1L, BookingStatus.PENDING));
        Long id = saved.getId();
        int threads = 20;
        List<Future<String>> futures = new ArrayList<>();


        // when
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
            for (int i = 0; i < threads; i++) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    start.await();
                    try {
                        bookingService.confirm(id);
                        return "OK";
                    } catch (Exception ex) {
                        return ex.getClass().getSimpleName();
                    }
                }));
            }
            ready.await();
            start.countDown();

        }
        // then
        List<String> results = new ArrayList<>();
        for (Future<String> future : futures) {
            results.add(future.get(10, TimeUnit.SECONDS));
        }
        assertThat(results).filteredOn(s -> s.equals("OK")).hasSize(1);
        Booking confirmed = repository.findById(id).orElseThrow();
        assertThat(results).filteredOn(s -> !s.equals("OK"))
                .allMatch(s -> s.equals("BookingNotConfirmableException") || s.equals("ObjectOptimisticLockingFailureException"));
        assertThat(confirmed.getStatus()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(confirmed.getVersion()).isEqualTo(1);

    }
}
