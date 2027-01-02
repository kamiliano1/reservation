package com.reservation.booking;

import com.reservation.booking.clients.ResourceLookup;
import com.reservation.booking.dto.BookingResponse;
import com.reservation.booking.entity.Booking;
import com.reservation.booking.entity.BookingStatus;
import com.reservation.booking.exception.ResourceNotFoundException;
import com.reservation.booking.exception.ResourceServiceUnavailableException;
import com.reservation.booking.repository.BookingRepository;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@SpringBootTest(properties = {
        "spring.datasource.username=test",
        "spring.datasource.password=test",
        "spring.datasource.url=jdbc:postgresql://localhost:1/test",
})
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
public class BookingHttpTest {
    @Autowired
    MockMvcTester tester;

    @Autowired
    Helper helper;

    @Autowired
    ObjectMapper objectMapper;

    @Autowired
    BookingRepository repository;

    @MockitoBean
    ResourceLookup resourceLookup;

    Long NOT_EXISTING_ID = 999999L;

    @BeforeEach
    void setUp() {
        repository.deleteAll();
        when(resourceLookup.getResource(6L))
                .thenReturn(helper.resource(6L, 8, 13));
    }

    private MvcTestResult testResult(String requestBody) {
        return tester.post()
                .uri("/api/bookings")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody)
                .with(helper.authenticated())
                .exchange();
    }

    private MvcTestResult testDelete(Long id) {
        return tester.delete()
                .uri("/api/bookings/" + id)
                .contentType(MediaType.APPLICATION_JSON)
                .with(helper.authenticated())
                .exchange();
    }

    private MvcTestResult testConfirm(Long id) {
        return tester.post()
                .uri("/api/bookings/" + id + "/confirm")
                .contentType(MediaType.APPLICATION_JSON)
                .with(helper.authenticated())
                .exchange();
    }

    private String bodyWith(int resourceId, int startHour, int endHour) {
        Instant date = Instant.parse("2029-01-01T00:00:00Z");
        Map<String, Object> map = new HashMap<>();
        map.put("userId", "John");
        map.put("resourceId", resourceId);
        map.put("startTime", date.plus(startHour, ChronoUnit.HOURS));
        map.put("endTime", date.plus(endHour, ChronoUnit.HOURS));
        return objectMapper.writeValueAsString(map);
    }

    //
    //  Create
    //
    @Test
    void returns201AndLocationForValidBooking() {
        // given + when
        MvcTestResult result = testResult(bodyWith(6, 11, 12));
        // then
        BookingResponse response = assertThat(result).bodyJson()
                .convertTo(BookingResponse.class)
                .actual();
        assertThat(result).hasStatus(HttpStatus.CREATED);
        Booking created = repository.findAll().getFirst();
        assertThat(response.id()).isEqualTo(created.getId());
        assertThat(response.resourceId()).isEqualTo(created.getResourceId());
        assertThat(response.userId()).isEqualTo(created.getUserId());
        assertThat(response.startTime()).isEqualTo(created.getStartTime());
        assertThat(response.endTime()).isEqualTo(created.getEndTime());
        assertThat(response.status()).isEqualTo(created.getStatus());
        String location = result.getResponse().getHeader(HttpHeaders.LOCATION);
        assertThat(location).endsWith("/api/bookings/" + created.getId());
        assertThat(repository.findAll()).hasSize(1);
    }

    @Test
    void returns400WhenOutsideOpeningHours() {
        // given + when
        MvcTestResult result = testResult(bodyWith(6, 11, 14));
        // then
        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson().extractingPath("$.detail")
                .asString().contains("08:00 to 13:00");
        assertThat(repository.findAll()).isEmpty();
    }

    @Test
    void returns503WhenResourceServiceIsDown() {
        // given + when
        when(resourceLookup.getResource(1000L))
                .thenThrow(new ResourceServiceUnavailableException(new RuntimeException("connection refused"), "Resource service is currently unavailable"));
        MvcTestResult result = testResult(bodyWith(1000, 11, 14));
        // then
        assertThat(result).hasStatus(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(result).bodyJson().extractingPath("$.detail")
                .asString().contains("Resource service is currently unavailable");
        assertThat(result).bodyJson().extractingPath("$.title")
                .asString().contains("Service Unavailable");
        assertThat(result).bodyJson().extractingPath("$.detail")
                .asString().doesNotContain("connection refused");
        assertThat(repository.findAll()).isEmpty();
    }


    @Test
    void returns404WhenResourceDoesNotExist() {
        // given + when
        Long id = 60L;
        when(resourceLookup.getResource(id))
                .thenThrow(new ResourceNotFoundException(id));
        MvcTestResult result = testResult(bodyWith(id.intValue(), 11, 14));
        // then
        assertThat(result).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(result).bodyJson().extractingPath("$.detail")
                .asString().contains(id.toString());
        assertThat(repository.findAll()).isEmpty();
    }

    @Test
    void returns409WhenTermIsTaken() {
        // given + when
        repository.save(helper.booking(6L, 9, 12, BookingStatus.PENDING));
        MvcTestResult result = testResult(bodyWith(6, 11, 12));
        // then
        assertThat(result).hasStatus(HttpStatus.CONFLICT);
        assertThat(result).bodyJson().extractingPath("$.detail")
                .asString().contains("booked");
        assertThat(repository.findAll()).hasSize(1);
    }

    static Stream<Arguments> invalidFields() {
        return Stream.of(
                Arguments.of("userId", null, "userId"),
                Arguments.of("userId", "x".repeat(37), "userId"),
                Arguments.of("resourceId", null, "resourceId"),
                Arguments.of("startTime", "2020-01-01T10:00:00Z", "startTime"),
                Arguments.of("startTime", null, "startTime"),
                Arguments.of("endTime", null, "endTime")
        );
    }

    private String body(String field, Object value) {
        Map<String, Object> map = new HashMap<>();
        map.put("userId", "John");
        map.put("resourceId", 6);
        map.put("startTime", "2029-01-01T11:00:00Z");
        map.put("endTime", "2029-01-01T12:00:00Z");
        map.put(field, value);
        return objectMapper.writeValueAsString(map);
    }

    @ParameterizedTest(name = "wrongField={0}, value={1}, expectedField={2}")
    @MethodSource("invalidFields")
    void returnsValidationErrorForInvalidField(String wrongField, Object value, String expectedField) {
        // given + when
        MvcTestResult result = testResult(body(wrongField, value));
        // then
        assertThat(result)
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson()
                .extractingPath("$.errors")
                .asInstanceOf(InstanceOfAssertFactories.MAP)
                .containsOnlyKeys(expectedField);

    }

    @ParameterizedTest(name = "wrongField={0}, value={1}, expectedDetail={2}")
    @CsvSource(value = {
            "startTime,  2029-01-01T14:00:00Z,  Start time must be before end time",
            "endTime,    2029-01-02T12:00:00Z,  Booked reservation must start and end at the same day",
    })
    void returnsDetailsForInvalidField(String wrongField, Object value, String expectedDetail) {
        // given + when
        MvcTestResult result = testResult(body(wrongField, value));
        // then
        assertThat(result)
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson()
                .extractingPath("$.detail")
                .asString().contains(expectedDetail);
    }

    //
    //  Delete
    //
    @ParameterizedTest
    @EnumSource(value = BookingStatus.class, names = {"PENDING", "CONFIRMED"})
    void returns204WhenBookingIsCancelled(BookingStatus status) {
        // given
        Booking saved = repository.save(helper.booking(6L, 9, 12, status));
        Long id = saved.getId();
        // when
        MvcTestResult result = testDelete(id);
        // then
        assertThat(result).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(repository.findAll()).hasSize(1);
        assertThat(repository.findById(id).orElseThrow())
                .extracting(Booking::getStatus)
                .isEqualTo(BookingStatus.CANCELLED);
    }

    @Test
    void returns404ForDeleteNotExistingBooking() {
        // given + when
        MvcTestResult result = testDelete(NOT_EXISTING_ID);
        // then
        assertThat(result)
                .hasStatus(HttpStatus.NOT_FOUND)
                .bodyJson()
                .extractingPath("$.detail")
                .asString().contains(NOT_EXISTING_ID.toString());
        assertThat(repository.findAll()).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(value = BookingStatus.class, names = {"CANCELLED", "EXPIRED"})
    void returns409ForDeleteBookingWithWrongStatus(BookingStatus status) {
        // given + when
        Booking saved = repository.save(helper.booking(6L, 9, 12, status));
        MvcTestResult result = testDelete(saved.getId());
        // then
        assertThat(result)
                .hasStatus(HttpStatus.CONFLICT)
                .bodyJson()
                .extractingPath("$.detail")
                .asString().contains(status.toString());
        assertThat(repository.findAll()).hasSize(1);
        assertThat(repository.findById(saved.getId()).orElseThrow())
                .extracting(Booking::getStatus)
                .isEqualTo(status);
    }
    //
    // Confirm
    //

    @Test
    void returns200WhenBookingIsConfirmed() {
        // given
        Booking saved = repository.save(helper.booking(6L, 9, 12, BookingStatus.PENDING));
        Long id = saved.getId();
        // when
        MvcTestResult result = testConfirm(id);
        // then
        assertThat(result).hasStatus(HttpStatus.OK)
                .bodyJson()
                .extractingPath("$.status")
                .asString()
                .contains("CONFIRMED");


        assertThat(repository.findAll()).hasSize(1);
        assertThat(repository.findById(id).orElseThrow())
                .extracting(Booking::getStatus)
                .isEqualTo(BookingStatus.CONFIRMED);
    }

    @Test
    void returns404ForConfirmNotExistingBooking() {
        // given + when
        MvcTestResult result = testConfirm(NOT_EXISTING_ID);
        // then
        assertThat(result)
                .hasStatus(HttpStatus.NOT_FOUND)
                .bodyJson()
                .extractingPath("$.detail")
                .asString().contains(NOT_EXISTING_ID.toString());
        assertThat(repository.findAll()).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(value = BookingStatus.class, names = "PENDING", mode = EnumSource.Mode.EXCLUDE)
    void returns409ForConfirmBookingWithWrongStatus(BookingStatus status) {
        // given + when
        Booking saved = repository.save(helper.booking(6L, 9, 12, status));
        MvcTestResult result = testConfirm(saved.getId());
        // then
        assertThat(result)
                .hasStatus(HttpStatus.CONFLICT)
                .bodyJson()
                .extractingPath("$.detail")
                .asString().contains(status.toString());
        assertThat(repository.findAll()).hasSize(1);
        assertThat(repository.findById(saved.getId()).orElseThrow())
                .extracting(Booking::getStatus)
                .isEqualTo(status);
    }

    @Test
    void returnsBookingsSortedByStartTimeThenId() {
        // given
        Booking saved = repository.save(helper.booking(3L, 15, 20, BookingStatus.PENDING));
        Long id1 = saved.getId();
        Long id2 = repository.save(helper.booking(1L, 15, 20, BookingStatus.PENDING)).getId();
        Long id3 = repository.save(helper.booking(2L, 15, 20, BookingStatus.PENDING)).getId();
        Long id4 = repository.save(helper.booking(4L, 12, 20, BookingStatus.PENDING)).getId();
        saved.setStatus(BookingStatus.CONFIRMED);
        repository.save(saved);
        // when
        MvcTestResult result = tester.get()
                .uri("/api/bookings")
                .with(helper.authenticated())
                .exchange();
        // then
        assertThat(result)
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .extractingPath("$.content[*].id")
                .asInstanceOf(InstanceOfAssertFactories.LIST)
                .extracting(Objects::toString)
                .containsExactly(id4.toString(), id1.toString(), id2.toString(), id3.toString());

    }

    @Test
    void returns401forUnauthorized() {
        // given + when
        MvcTestResult result = tester.get()
                .uri("/api/bookings")
                .exchange();
        // then
        assertThat(result).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void returns200forUnauthorizedHealthCheck() {
        // given + when
        MvcTestResult result = tester.get()
                .uri("/actuator/health")
                .exchange();
        // then
        assertThat(result).hasStatus(HttpStatus.OK);
    }
}
