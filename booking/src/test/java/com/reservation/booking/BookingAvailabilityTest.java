package com.reservation.booking;

import com.reservation.booking.clients.ResourceLookup;
import com.reservation.booking.dto.AvailabilityResponse;
import com.reservation.booking.dto.AvailableSlot;
import com.reservation.booking.entity.BookingStatus;
import com.reservation.booking.repository.BookingRepository;
import com.reservation.booking.service.BookingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.stream.Stream;

import static org.mockito.Mockito.when;


import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {
        "spring.datasource.username=test",
        "spring.datasource.password=test",
        "spring.datasource.url=jdbc:postgresql://localhost:1/test",
})
@Import(TestcontainersConfiguration.class)
public class BookingAvailabilityTest {

    @Autowired
    BookingRepository repository;

    @Autowired
    BookingService service;

    @Autowired
    Helper helper;

    @MockitoBean
    ResourceLookup resourceLookup;

    @BeforeEach
    void cleanDatabase() {
        repository.deleteAll();
    }

    @BeforeEach
    void setUp() {
        when(resourceLookup
                .getResource(11L))
                .thenReturn(helper.resource(11L, 8, 16));
        when(resourceLookup
                .getResource(13L))
                .thenReturn(helper.resource(13L, 0, 23, "Europe/Warsaw"));
        when(resourceLookup
                .getResource(14L))
                .thenReturn(helper.resource(14L, 0, 23));
    }

    static final int OPENING_HOUR = 10;
    static final int CLOSING_HOUR = 12;
    static final int RESERVATION_START = 8;
    static final int RESERVATION_END = 16;

    static AvailableSlot slot(int start, int end) {
        return new AvailableSlot(LocalTime.of(start, 0), LocalTime.of(end, 0));
    }

    static Stream<Arguments> reservations() {
        return Stream.of(
                Arguments.of("No reservation", List.of(), List.of(slot(8, 16))),
                Arguments.of("One in the middle", List.of(10, 12), List.of(slot(8, 10), slot(12, 16))),
                Arguments.of("One from the opening", List.of(8, 10), List.of(slot(10, 16))),
                Arguments.of("One till close", List.of(14, 16), List.of(slot(8, 14))),
                Arguments.of("Whole day", List.of(8, 16), List.of()),
                Arguments.of("One and after that second", List.of(9, 10, 10, 11), List.of(slot(8, 9), slot(11, 16)))
        );
    }

    @ParameterizedTest(name = "description={0} reservations={1} expected ranges={2}")
    @MethodSource("reservations")
    void returnsAvailabilityForGivenReservations(String description, List<Integer> bookedHours, List<AvailableSlot> expected) {
        // given
        for (int i = 0; i < bookedHours.size(); i = i + 2) {
            repository.save(helper.booking(11L, bookedHours.get(i), bookedHours.get(i + 1), BookingStatus.PENDING));
        }
        // when
        AvailabilityResponse result = service.getAvailability(11L, LocalDate.parse("2029-01-01"));
        // then
        assertThat(result.availableSlots()).containsExactlyElementsOf(expected);
        assertThat(result.resourceId()).isEqualTo(11L);
        assertThat(result.timezone()).isEqualTo("UTC");
    }

    @ParameterizedTest
    @EnumSource(value = BookingStatus.class, names = {"CANCELLED", "EXPIRED"})
    void ignoresBookingsWithStatus(BookingStatus status) {
        // given
        repository.save(helper.booking(11L, OPENING_HOUR, CLOSING_HOUR, status));
        // when
        AvailabilityResponse result = service.getAvailability(11L, LocalDate.parse("2029-01-01"));
        // then
        assertThat(result.availableSlots()).containsExactly(slot(RESERVATION_START, RESERVATION_END));

    }

    @ParameterizedTest
    @EnumSource(value = BookingStatus.class, names = {"PENDING", "CONFIRMED"})
    void acceptsBookingsWithStatus(BookingStatus status) {
        // given
        repository.save(helper.booking(11L, OPENING_HOUR, CLOSING_HOUR, status));
        // when
        AvailabilityResponse result = service.getAvailability(11L, LocalDate.parse("2029-01-01"));
        // then
        assertThat(result.availableSlots()).containsExactly(slot(8, 10), slot(12, 16));

    }

    @Test
    void ignoresBookingsOfOtherResources() {
        // given
        repository.save(helper.booking(12L, OPENING_HOUR, CLOSING_HOUR, BookingStatus.CONFIRMED));
        // when
        AvailabilityResponse result = service.getAvailability(11L, LocalDate.parse("2029-01-01"));
        // then
        assertThat(result.availableSlots()).containsExactly(slot(RESERVATION_START, RESERVATION_END));
    }

    @Test
    void ignoresBookingsFromOtherDays() {
        // given
        repository.save(helper.booking(11L, OPENING_HOUR, CLOSING_HOUR, BookingStatus.CONFIRMED, 1));
        // when
        AvailabilityResponse result = service.getAvailability(11L, LocalDate.parse("2029-01-01"));
        // then
        assertThat(result.availableSlots()).containsExactly(slot(RESERVATION_START, RESERVATION_END));
    }

    static Stream<Arguments> seasons() {
        return Stream.of(
                Arguments.of("Winter, UTC+1", "2029-01-15", List.of(slot(8, 10), slot(11, 16))),
                Arguments.of("Winter, UTC+1", "2029-10-28", List.of(slot(8, 10), slot(11, 16))),
                Arguments.of("Summer, UTC+2", "2029-07-15", List.of(slot(8, 11), slot(12, 16))),
                Arguments.of("Summer, UTC+2", "2029-03-25", List.of(slot(8, 11), slot(12, 16)))
        );
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("seasons")
    void convertsBookingToResourceTimezone(String season, String date, List<AvailableSlot> expected) {
        // given
        when(resourceLookup
                .getResource(18L))
                .thenReturn(helper.resource(18L, 8, 16, "Europe/Warsaw"));

        repository.save(helper.booking(18L, 9, 10, date, BookingStatus.CONFIRMED));
        // when
        AvailabilityResponse result = service.getAvailability(18L, LocalDate.parse(date));
        // then
        assertThat(result.availableSlots()).containsExactlyElementsOf(expected);

    }

    @Test
    void handlesDayWith23Hours() {
        // given
        repository.save(helper.booking(13L, 22, 23, "2029-03-25", BookingStatus.CONFIRMED));
        // when
        AvailabilityResponse result = service.getAvailability(13L, LocalDate.parse("2029-03-25"));
        AvailabilityResponse resultNextDay = service.getAvailability(13L, LocalDate.parse("2029-03-26"));
        // then
        System.out.println(resultNextDay + " resultNextDay");
        System.out.println(result + " result");
        assertThat(result.availableSlots()).containsExactly(slot(0, 23));
        assertThat(resultNextDay.availableSlots()).containsExactly(slot(1, 23));

    }

    static Stream<Arguments> longestDay() {
        return Stream.of(
                Arguments.of("Last hour of the same day", 21, 22, List.of(slot(0, 22)), List.of(slot(0, 23))),
                Arguments.of("First hour of next day", 23, 24, List.of(slot(0, 23)), List.of(slot(1, 23)))
        );
    }

    @ParameterizedTest(name = "{0} start {1} end {2} expected same day {3} expected next day {4}")
    @MethodSource("longestDay")
    void handlesDayWith25Hours(String season, int startTime, int endTime, List<AvailableSlot> expected, List<AvailableSlot> expectedNextDay) {
        // given
        repository.save(helper.booking(13L, startTime, endTime, "2029-10-28", BookingStatus.CONFIRMED));
        // when
        AvailabilityResponse result = service.getAvailability(13L, LocalDate.parse("2029-10-28"));
        AvailabilityResponse resultNextDay = service.getAvailability(13L, LocalDate.parse("2029-10-29"));
        // then
        assertThat(result.availableSlots()).containsExactlyInAnyOrderElementsOf(expected);
        assertThat(resultNextDay.availableSlots()).containsExactlyInAnyOrderElementsOf(expectedNextDay);

    }


    @Test
    void whenBookedNextDayOfTimezone() {
        // given
        repository.save(helper.booking(13L, 22, 23, "2029-07-15", BookingStatus.CONFIRMED));
        // Start at 22:00 it's 00:00 resource time next day
        // End at 23:00 it's 01:00 resource time next day
        // when
        AvailabilityResponse resultSameDay = service.getAvailability(13L, LocalDate.parse("2029-07-15"));
        AvailabilityResponse resultNextDay = service.getAvailability(13L, LocalDate.parse("2029-07-16"));
        // then
        assertThat(resultSameDay.availableSlots()).containsExactly(slot(0, 23));
        assertThat(resultNextDay.availableSlots()).containsExactly(slot(1, 23));

    }
}
