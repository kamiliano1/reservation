package com.reservation.booking;

import com.reservation.booking.clients.ResourceLookup;
import com.reservation.booking.dto.BookingResponse;
import com.reservation.booking.entity.Booking;
import com.reservation.booking.entity.BookingStatus;
import com.reservation.booking.exception.ResourceServiceUnavailableException;
import com.reservation.booking.repository.BookingRepository;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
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

import java.util.HashMap;
import java.util.Map;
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
public class HttpTest {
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

    @BeforeEach
    void cleanDatabase() {
        repository.deleteAll();
        when(resourceLookup.getResource(6L))
                .thenReturn(helper.resource(6L, 8, 13));
        when(resourceLookup.getResource(1000L))
                .thenThrow(new ResourceServiceUnavailableException(new RuntimeException("connection refused"), "Resource service is currently unavailable"));


    }

    @Test
    void returnForValidBooking() {
        // given
        String requestBody = """
                {
                    "userId":"John",
                    "resourceId":6,
                    "startTime":"2029-01-01T11:00:00Z",
                    "endTime":"2029-01-01T12:01:00Z"
                }
                """;
        // when
        MvcTestResult result = tester.post()
                .uri("/api/bookings")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody)
                .exchange();
        // then
        BookingResponse response = assertThat(result).bodyJson()
                .convertTo(BookingResponse.class)
                .actual();

        Booking created = repository.findAll().getFirst();
        assertThat(result).hasStatus(HttpStatus.CREATED);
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
    void returnForBookingOutsideReservationOpeningHour() {
        // given
        String requestBody = """
                {
                    "userId":"John",
                    "resourceId":6,
                    "startTime":"2029-01-01T11:00:00Z",
                    "endTime":"2029-01-01T14:01:00Z"
                }
                """;
        // when
        MvcTestResult result = tester.post()
                .uri("/api/bookings")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody)
                .exchange();
        // then
        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson().extractingPath("$.detail")
                .asString().contains("08:00 to 13:00");
        assertThat(repository.findAll()).isEmpty();
    }

    @Test
    void returnForUnavailableResourceService() {
        // given
        String requestBody = """
                {
                    "userId":"John",
                    "resourceId":1000,
                    "startTime":"2029-01-01T11:00:00Z",
                    "endTime":"2029-01-01T14:01:00Z"
                }
                """;
        // when
        MvcTestResult result = tester.post()
                .uri("/api/bookings")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody)
                .exchange();
        // then
        assertThat(result).hasStatus(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(result).bodyJson().extractingPath("$.detail")
                .asString().contains("unavailable");
        assertThat(repository.findAll()).isEmpty();
    }

    @Test
    void returnForBookingTaken() {
        // given
        String requestBody = """
                {
                    "userId":"John",
                    "resourceId":6,
                    "startTime":"2029-01-01T11:00:00Z",
                    "endTime":"2029-01-01T12:01:00Z"
                }
                """;
        tester.post()
                .uri("/api/bookings")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody)
                .exchange();
        // when
        MvcTestResult result = tester.post()
                .uri("/api/bookings")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody)
                .exchange();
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
                Arguments.of("startTime", "2020-01-01T10:00:00Z", "startTime")
        );
    }

    private String body(String field, Object value) {
        Map<String, Object> map = new HashMap<>();
        map.put("userId", "John");
        map.put("resourceId", 6);
        map.put("startTime", "2029-01-01T11:00:00Z");
        map.put("endTime", "2029-01-01T12:01:00Z");
        map.put(field, value);
        return objectMapper.writeValueAsString(map);
    }

    @ParameterizedTest(name = "wrongField={0}, value={1}, expectedField={2}")
    @MethodSource("invalidFields")
    void returnsValidationErrorForInvalidField(String wrongField, Object value, String expectedField) {
        // given + when
        MvcTestResult result = tester.post()
                .uri("/api/bookings")
                .content(body(wrongField, value))
                .contentType(MediaType.APPLICATION_JSON)
                .exchange();
        // then
        assertThat(result)
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson()
                .extractingPath("$.errors")
                .asInstanceOf(InstanceOfAssertFactories.MAP)
                .containsOnlyKeys(expectedField);

    }

}
