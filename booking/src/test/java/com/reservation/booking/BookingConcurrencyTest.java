package com.reservation.booking;

import com.reservation.booking.clients.ResourceLookup;
import com.reservation.booking.dto.BookingRequest;
import com.reservation.booking.entity.Booking;
import com.reservation.booking.entity.BookingStatus;
import com.reservation.booking.repository.BookingRepository;
import com.reservation.booking.service.BookingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@SpringBootTest(properties = {
        "spring.datasource.username=test",
        "spring.datasource.password=test",
        "spring.datasource.url=jdbc:postgresql://localhost:1/test",
})
@Import(TestcontainersConfiguration.class)
public class BookingConcurrencyTest {

    @Autowired
    BookingService bookingService;

    @Autowired
    BookingRepository repository;

    @MockitoBean
    ResourceLookup resourceLookup;

    @Autowired
    Helper helper;

    @BeforeEach
    void cleanDatabase() {
        repository.deleteAll();
        when(resourceLookup.getResource(1L))
                .thenReturn(helper.resource(1L, 8, 20));
    }

    @Test
    void onlyOneOfConcurrentConfirmsSucceeds() throws Exception {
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

    @Test
//    @RepeatedTest(10) - with this test might last longer due to deadlock
    void concurrencyBookingSameTerm() throws Exception {
        // given
        BookingRequest request = new BookingRequest(
                1L, "testUser",
                Instant.parse("2027-01-15T12:00:00Z"),
                Instant.parse("2027-01-15T13:00:00Z"));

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
                        bookingService.create(request);
                        return "OK";
                    } catch (Exception ex) {
                        return ex.getClass().getSimpleName();
                    }
                }));
            }
            ready.await();
            start.countDown();
            // then
            List<String> results = new ArrayList<>();
            for (Future<String> future : futures) {
                results.add(future.get(60, TimeUnit.SECONDS));
            }
            assertThat(results).filteredOn(s -> s.equals("OK")).hasSize(1);
            assertThat(results).filteredOn(s -> s.equals("BookingConflictException")).hasSize(threads - 1);
            assertThat(repository.findAll()).hasSize(1);
        }
    }

}
