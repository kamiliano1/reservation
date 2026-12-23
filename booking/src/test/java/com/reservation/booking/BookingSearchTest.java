package com.reservation.booking;

import com.reservation.booking.dto.BookingResponse;
import com.reservation.booking.entity.Booking;
import com.reservation.booking.entity.BookingStatus;
import com.reservation.booking.exception.InvalidSortException;
import com.reservation.booking.repository.BookingRepository;
import com.reservation.booking.service.BookingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = {
        "spring.datasource.username=test",
        "spring.datasource.password=test",
        "spring.datasource.url=jdbc:postgresql://localhost:1/test",
})
@Import(TestcontainersConfiguration.class)
public class BookingSearchTest {


    @Autowired
    BookingRepository repository;

    @Autowired
    BookingService service;

    public Booking booking(String userId, Long resourceId, long startHour, long endHour, BookingStatus status) {
        Booking booking = new Booking();
        booking.setResourceId(resourceId);
        booking.setUserId(userId);
        Instant time = Instant.parse("2027-01-15T00:00:00Z");
        booking.setStartTime(time.plus(startHour, ChronoUnit.HOURS));
        booking.setEndTime(time.plus(endHour, ChronoUnit.HOURS));
        booking.setStatus(status);
        return booking;
    }

    public Page<BookingResponse> page(String userId, Long resourceId, BookingStatus status) {
        return service.search(userId, resourceId, status,
                PageRequest.of(0, 20, Sort.by("startTime", "id")));

    }

    public Page<BookingResponse> page(int pageNumber, int pageSize) {
        return service.search(null, null, null,
                PageRequest.of(pageNumber, pageSize, Sort.by("startTime", "id")));
    }

    public Page<BookingResponse> tiebreaker(int pageNumber, int pageSize) {
        return service.search(null, null, null,
                PageRequest.of(pageNumber, pageSize, Sort.by("status")));
    }

    public void createBookings() {
        repository.saveAll(List.of(
                booking("John", 1L, 7, 8, BookingStatus.PENDING),
                booking("John", 10L, 9, 14, BookingStatus.CONFIRMED),
                booking("Andrew", 2L, 8, 9, BookingStatus.PENDING),
                booking("Mathew", 3L, 8, 12, BookingStatus.CANCELLED),
                booking("Tom", 4L, 15, 19, BookingStatus.CANCELLED),
                booking("Ali", 4L, 11, 19, BookingStatus.CONFIRMED),
                booking("Alice", 5L, 5, 12, BookingStatus.CONFIRMED),
                booking("Tywin", 6L, 6, 11, BookingStatus.EXPIRED),
                booking("Tyrion", 7L, 16, 22, BookingStatus.EXPIRED)
        ));
    }

    @BeforeEach
    void cleanDatabase() {
        repository.deleteAll();
    }

    @Test
    void searchWithoutFilter() {
        // given
        createBookings();
        // when
        Page<BookingResponse> page = page(null, null, null);
        // then
        assertThat(page.getTotalElements()).isEqualTo(9);
    }

    static Stream<Arguments> filters() {
        return Stream.of(
                Arguments.of("John", null, null, List.of("John", "John")),
                Arguments.of(null, 4L, null, List.of("Tom", "Ali")),
                Arguments.of(null, null, BookingStatus.CONFIRMED, List.of("John", "Ali", "Alice")),
                Arguments.of(null, 4L, BookingStatus.CONFIRMED, List.of("Ali")),
                Arguments.of(null, 6L, BookingStatus.CONFIRMED, List.of()),
                Arguments.of("UnknownUser", null, null, List.of())
        );
    }

    @ParameterizedTest(name = "userId={0}, resourceId={1}, status={2}")
    @MethodSource("filters")
    void filtersBookings(String userId, Long resourceId, BookingStatus status, List<String> expectedUsers) {
        // given
        createBookings();
        // when
        Page<BookingResponse> page = page(userId, resourceId, status);
        // then
        assertThat(page.getTotalElements()).isEqualTo(expectedUsers.size());
        assertThat(page.getContent()).extracting(BookingResponse::userId).containsExactlyInAnyOrderElementsOf(expectedUsers);

    }

    @Test
    void pagination() {
        // given
        createBookings();
        // when
        Page<BookingResponse> firstPage = page(0, 3);
        Page<BookingResponse> secondPage = page(1, 3);
        Page<BookingResponse> thirdPage = page(2, 3);
        //then
        assertThat(firstPage.getTotalPages()).isEqualTo(3);
        assertThat(firstPage.getTotalElements()).isEqualTo(9);
        assertThat(firstPage.getContent()).extracting(BookingResponse::userId).containsExactly("Alice", "Tywin", "John");
        assertThat(secondPage.getContent()).extracting(BookingResponse::userId).containsExactly("Andrew", "Mathew", "John");
        assertThat(thirdPage.getContent()).extracting(BookingResponse::userId).containsExactly("Ali", "Tom", "Tyrion");
        assertThat(thirdPage.getContent()).hasSize(3);
    }

    @Test
    void descendingPagination() {
        // given
        createBookings();
        // when
        Page<BookingResponse> page = service.search(null, null, null,
                PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "startTime")));
        // then
        assertThat(page.getContent().getFirst().userId()).isEqualTo("Tyrion");
        assertThat(page.getContent().getLast().userId()).isEqualTo("Alice");
    }

    @Test
    void thrownWheInvalidTypeOfSort() {
        // given
        createBookings();
        String invalidField = "bookingId";
        // when + then
        assertThatThrownBy(() -> service.search(null, null, null,
                PageRequest.of(0, 20, Sort.by("startTime", invalidField))))
                .isInstanceOf(InvalidSortException.class)
                .hasMessageContaining(invalidField);

    }

    @Test
    void ordersByIdWhenSortValuesAreEqual() {
        // given
        repository.saveAll(List.of(
                booking("John", 1L, 7, 8, BookingStatus.PENDING),
                booking("Tywin", 2L, 7, 8, BookingStatus.PENDING),
                booking("Andrew", 3L, 7, 8, BookingStatus.PENDING),
                booking("Mathew", 4L, 7, 8, BookingStatus.PENDING),
                booking("Tom", 5L, 7, 8, BookingStatus.PENDING)
        ));
        List<String> names = new ArrayList<>();
        // when
        for (int i = 0; i < 5; i++) {
            names.add(tiebreaker(i, 1).getContent().getFirst().userId());
        }
        // then
        assertThat(names).containsExactly("John", "Tywin", "Andrew", "Mathew", "Tom");
        Page<BookingResponse> page = tiebreaker(0, 1);
        assertThat(page.getTotalPages()).isEqualTo(5);
        assertThat(page.getTotalElements()).isEqualTo(5);
    }

}
