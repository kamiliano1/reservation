package com.reservation.booking;

import com.reservation.booking.clients.ResourceLookup;
import com.reservation.booking.dto.BookingRequest;
import com.reservation.booking.dto.BookingResponse;
import com.reservation.booking.entity.Booking;
import com.reservation.booking.entity.BookingStatus;
import com.reservation.booking.exception.*;
import com.reservation.booking.repository.BookingRepository;
import com.reservation.booking.service.BookingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@SpringBootTest(properties = {
        "spring.datasource.username=test",
        "spring.datasource.password=test",
        "spring.datasource.url=jdbc:postgresql://localhost:1/test",
})
@Import(TestcontainersConfiguration.class)
public class BookingServiceTest {

    @Autowired
    BookingRepository repository;

    @Autowired
    BookingService service;

    @Autowired
    Helper helper;

    @MockitoBean
    ResourceLookup resourceLookup;

    private static final Instant DAY = Instant.now()
            .plus(2, ChronoUnit.DAYS)
            .truncatedTo(ChronoUnit.DAYS);

    @BeforeEach
    void cleanDatabase() {
        repository.deleteAll();
    }

    @BeforeEach
    void setUp() {
        when(resourceLookup
                .getResource(11L))
                .thenReturn(helper.resource(11L, 8, 20));
        when(resourceLookup
                .getResource(12L))
                .thenReturn(helper.resource(12L, 8, 20));
        when(resourceLookup
                .getResource(70L))
                .thenReturn(helper.resource());

    }

    private BookingRequest booking(Long resourceId, long fromHour, long toHour) {
        Instant start = DAY.plus(fromHour, ChronoUnit.HOURS);
        Instant end = DAY.plus(toHour, ChronoUnit.HOURS);
        return new BookingRequest(resourceId, "testUser", start, end);
    }


    private BookingRequest bookingOn(String day, long fromUtcHour, long toUtcHour) {
        Instant startDate = Instant.parse(day);
        Instant start = startDate.plus(fromUtcHour, ChronoUnit.HOURS);
        Instant end = startDate.plus(toUtcHour, ChronoUnit.HOURS);
        return new BookingRequest(70L, "testUser", start, end);
    }


    @Test
    void createBooking() {
        // given
        BookingRequest request = booking(11L, 10, 12);
        // when
        BookingResponse response = service.create(request);
        // then
        assertThat(response.id()).isNotNull();
        assertThat(response.userId()).isEqualTo("testUser");
        assertThat(response.status()).isEqualTo(BookingStatus.PENDING);
    }

    @Test
    void throwWhenTimesOverlap() {
        // given
        BookingRequest request = booking(11L, 10, 12);
        service.create(request);
        // when + then
        assertThatThrownBy(() -> service.create(request))
                .isInstanceOf(BookingConflictException.class)
                .hasMessageContaining("Resource is already booked in this time range");
    }

    @Test
    void throwWhenTimesPartlyOverlap() {
        // given
        service.create(booking(11L, 10, 12));
        // when + then
        assertThatThrownBy(() -> service.create(booking(11L, 11, 13)))
                .isInstanceOf(BookingConflictException.class)
                .hasMessageContaining("Resource is already booked in this time range");
    }

    @Test
    void throwWhenOneInsideAnother() {
        // given
        service.create(booking(11L, 10, 14));
        // when + then
        assertThatThrownBy(() -> service.create(booking(11L, 11, 13)))
                .isInstanceOf(BookingConflictException.class)
                .hasMessageContaining("Resource is already booked in this time range");
    }

    @Test
    void whenTimesNotOverlapBackToBack() {
        // given
        service.create(booking(11L, 10, 12));
        // when
        service.create(booking(11L, 12, 14));
        // then
        List<BookingResponse> bookingList = service.findAll();
        assertThat(bookingList).hasSize(2);
    }

    @Test
    void whenTimesNotOverlapBackToBackDifferentOrder() {
        // given
        service.create(booking(11L, 12, 14));
        // when
        service.create(booking(11L, 10, 12));
        // then
        List<BookingResponse> bookingList = service.findAll();
        assertThat(bookingList).hasSize(2);
    }

    @Test
    void allowsSameTimeOnDifferentResources() {
        // given
        service.create(booking(11L, 12, 14));
        // when
        service.create(booking(12L, 12, 14));
        // then
        List<BookingResponse> bookingList = service.findAll();
        assertThat(bookingList).hasSize(2);
    }

    @Test
    void throwWhenWrongHours() {
        // given + when + then
        assertThatThrownBy(() -> service.create(booking(11L, 12, 10)))
                .isInstanceOf(InvalidBookingTimeException.class)
                .hasMessageContaining("Start time must be before end time");
    }

    @Test
    void throwWhenExactTime() {
        // given + when + then
        assertThatThrownBy(() -> service.create(booking(11L, 12, 12)))
                .isInstanceOf(InvalidBookingTimeException.class)
                .hasMessageContaining("Start time must be before end time");
    }

    @Test
    void whenCancel() {
        // given
        BookingResponse response = service.create(booking(11L, 10, 12));
        Long id = response.id();
        // when
        service.cancel(id);
        // then
        Booking stored = repository.findById(id).orElseThrow();
        assertThat(stored.getStatus()).isEqualTo(BookingStatus.CANCELLED);
    }

    @Test
    void throwWhenNotExistingCancel() {
        // given + when + then
        assertThatThrownBy(() -> service.cancel(1000L))
                .isInstanceOf(BookingNotFoundException.class)
                .hasMessageContaining("1000");
    }

    @Test
    void throwWhenCancelCancelled() {
        // given
        BookingResponse response = service.create(booking(11L, 10, 12));
        Long id = response.id();
        service.cancel(id);
        // when + then
        assertThatThrownBy(() -> service.cancel(id))
                .isInstanceOf(BookingNotCancellableException.class)
                .hasMessageContaining("CANCELLED");
    }


    @Test
    void throwWhenExpiredCancel() {
        // given
        BookingResponse response = service.create(booking(11L, 10, 12));
        Long id = response.id();
        Booking stored = repository.findById(id).orElseThrow();
        stored.setStatus(BookingStatus.EXPIRED);
        repository.save(stored);
        // when + then
        assertThatThrownBy(() -> service.cancel(id))
                .isInstanceOf(BookingNotCancellableException.class)
                .hasMessageContaining("EXPIRED");
    }

    @Test
    void whenCreatedCancelledAndCreatedSameHours() {
        // given
        BookingResponse response = service.create(booking(11L, 10, 12));
        Long id = response.id();
        service.cancel(id);
        // when
        service.create(booking(11L, 10, 12));
        // then
        assertThat(repository.findAll())
                .hasSize(3)
                .extracting(Booking::getStatus)
                .containsExactlyInAnyOrder(BookingStatus.CANCELLED, BookingStatus.PENDING);

    }

    @Test
    void whenConfirm() {
        // given
        BookingResponse response = service.create(booking(11L, 10, 12));
        Long id = response.id();
        // when
        service.confirm(id);
        // then
        Booking stored = repository.findById(id).orElseThrow();
        assertThat(stored.getStatus()).isEqualTo(BookingStatus.CONFIRMED);
    }

    @Test
    void throwWhenConfirmNotExisted() {
        // given + when + then
        assertThatThrownBy(() -> service.confirm(100000L))
                .isInstanceOf(BookingNotFoundException.class)
                .hasMessageContaining("100000");
    }

    @ParameterizedTest
    @EnumSource(value = BookingStatus.class, names = "PENDING", mode = EnumSource.Mode.EXCLUDE)
    void throwWhenConfirmNotPending(BookingStatus status) {
        // given
        BookingResponse response = service.create(booking(11L, 10, 12));
        Long id = response.id();
        Booking stored = repository.findById(id).orElseThrow();
        stored.setStatus(status);
        repository.save(stored);
        // when + then
        assertThatThrownBy(() -> service.confirm(id))
                .isInstanceOf(BookingNotConfirmableException.class)
                .hasMessageContaining(status.name());
    }


    @Test
    void throwWhenConfirmAndCreate() {
        // given
        BookingResponse response = service.create(booking(11L, 10, 12));
        Long id = response.id();
        service.confirm(id);
        // when + then
        assertThatThrownBy(() -> service.create(booking(11L, 10, 12)))
                .isInstanceOf(BookingConflictException.class)
                .hasMessageContaining("Resource is already booked in this time range");
    }

    @Test
    void createBookingSameHoursAsResource() {
        // given + when
        BookingResponse response = service.create(booking(11L, 8, 20));
        // then
        ZonedDateTime start = response.startTime().atZone(ZoneOffset.UTC);
        ZonedDateTime end = response.endTime().atZone(ZoneOffset.UTC);
        assertThat(response.status()).isEqualTo(BookingStatus.PENDING);
        assertThat(start.getHour()).isEqualTo(8);
        assertThat(end.getHour()).isEqualTo(20);
    }

    @Test
    void throwWhenResourceDoesNotExist() {
        // given
        when(resourceLookup
                .getResource(100L))
                .thenThrow(new ResourceNotFoundException(100L));
        //  when + then
        assertThatThrownBy(() -> service.create(booking(100L, 8, 20)))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("100");
        assertThat(repository.findAll()).isEmpty();

    }

    @Test
    void throwWhenResourceIsUnavailable() {
        // given
        when(resourceLookup
                .getResource(1000L))
                .thenThrow(new ResourceServiceUnavailableException(new RuntimeException("connection refused"), "Resource service is currently unavailable"));
        // when + then
        assertThatThrownBy(() -> service.create(booking(1000L, 8, 20)))
                .isInstanceOf(ResourceServiceUnavailableException.class);
        assertThat(repository.findAll()).isEmpty();
    }


    @ParameterizedTest
    @CsvSource(value = {"7,20", "10,21"})
    void throwWhenBookingOutsideReservationHours(int from, int to) {
        // given + when + then
        assertThatThrownBy(() -> service.create(booking(11L, from, to)))
                .isInstanceOf(BookingOutsideOpeningHoursException.class)
                .hasMessageContaining("08:00 to 20:00");
        assertThat(repository.findAll()).isEmpty();
    }

    @Test
    void throwWhenBookingTillMidnight() {
        assertThatThrownBy(() -> service.create(booking(11L, 8, 24)))
                .isInstanceOf(BookingNotSameDayException.class);
        assertThat(repository.findAll()).isEmpty();
    }


    // season is only used to display test result
    // Winter from 18 till 19 it's 19-20 local time and resource is open
    @ParameterizedTest(name = "{0}: from {2}:00Z to {3}:00Z")
    @CsvSource(value = {
            "winter,2027-01-15T00:00:00Z,7,9",
            "winter,2027-01-15T00:00:00Z,18,19",
            "summer,2027-07-15T00:00:00Z,6,8",
            "summer,2027-07-15T00:00:00Z,17,18"
    })
    void acceptsBookingInsideOpeningHoursInResourceTimezone(String season, String day, int from, int to) {
        // given + when
        service.create(bookingOn(day, from, to));
        // then
        assertThat(repository.findAll()).hasSize(1);
    }

    // season is only used to display test result
    // Summer from 18 till 19 it's 20-21 local time and resource is close
    @ParameterizedTest(name = "{0}: from {2}:00Z to {3}:00Z")
    @CsvSource(value = {
            "winter, 2027-01-15T00:00:00Z, 6, 8",
            "winter, 2027-01-15T00:00:00Z, 19, 20",
            "summer, 2027-07-15T00:00:00Z, 5, 7",
            "summer, 2027-07-15T00:00:00Z, 18, 19"
    })
    void rejectsBookingOutsideOpeningHoursInResourceTimezone(String season, String day, int from, int to) {
        // given + when + then
        assertThatThrownBy(() -> service.create(bookingOn(day, from, to)))
                .isInstanceOf(BookingOutsideOpeningHoursException.class)
                .hasMessageContaining(helper.resource().timezone());
        assertThat(repository.findAll()).isEmpty();
    }

    @Test
    void rejectsBookingCrossingMidnightInResourceTimezone() {
        // given
        Instant start = Instant.parse("2027-01-15T22:30:00Z");
        Instant end = Instant.parse("2027-01-15T23:30:00Z");
        BookingRequest request = new BookingRequest(70L, "testUser", start, end);
        // when + then
        assertThatThrownBy(() -> service.create(request))
                .isInstanceOf(BookingNotSameDayException.class);
        assertThat(repository.findAll()).isEmpty();
    }


    @Test
    void sameBookingTimeInWinter() {
        // given + when
        service.create(bookingOn("2027-01-15T00:00:00Z", 18, 19));
        // then
        assertThat(repository.findAll()).hasSize(1);
    }

    @Test
    void sameBookingTimeInSummer() {
        assertThatThrownBy(() -> service.create(bookingOn("2027-07-15T00:00:00Z", 18, 19)))
                .isInstanceOf(BookingOutsideOpeningHoursException.class)
                .hasMessageContaining(helper.resource().timezone());
        assertThat(repository.findAll()).isEmpty();
    }

    @Test
    void returnsBookingById() {
        // given
        BookingRequest request = booking(11L, 10, 12);
        BookingResponse created = service.create(request);
        // when
        BookingResponse loaded = service.findById(created.id());
        // then
        assertThat(loaded).isEqualTo(created);

    }

    @Test
    void throwWhenBookingDoesNotExist() {
        // given + when + then
        Long id = Long.MAX_VALUE;
        assertThatThrownBy(() -> service.findById(id))
                .isInstanceOf(BookingNotFoundException.class)
                .hasMessageContaining(id.toString());
    }

    @Test
    void returnsCancelledBooking() {
        // given
        BookingRequest request = booking(11L, 10, 12);
        BookingResponse created = service.create(request);
        Long id = created.id();
        // when
        service.cancel(id);
        BookingResponse cancelled = service.findById(id);
        // then
        assertThat(cancelled.status()).isEqualTo(BookingStatus.CANCELLED);
    }

    @ParameterizedTest
    @EnumSource(value = BookingStatus.class)
    void returnsBookingInAnyStatus(BookingStatus status) {
        // given
        Booking request = helper.booking(11L, status);
        Booking saved = repository.save(request);
        // when
        Long id = saved.getId();
        BookingResponse response = service.findById(id);
        // then
        assertThat(response.status()).isEqualTo(status);
    }
}