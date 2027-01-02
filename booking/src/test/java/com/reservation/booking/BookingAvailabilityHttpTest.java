package com.reservation.booking;

import com.reservation.booking.clients.ResourceLookup;
import com.reservation.booking.entity.BookingStatus;
import com.reservation.booking.exception.ResourceNotFoundException;
import com.reservation.booking.repository.BookingRepository;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import java.util.List;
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
public class BookingAvailabilityHttpTest {

    @Autowired
    MockMvcTester tester;

    @Autowired
    Helper helper;

    @Autowired
    BookingRepository repository;

    @MockitoBean
    ResourceLookup resourceLookup;

    @BeforeEach
    void setUp() {
        repository.deleteAll();
    }


    @Test
    void return200AndBodyForValidParams() {
        when(resourceLookup.getResource(6L))
                .thenReturn(helper.resource(6L, 8, 13));
        repository.save(helper.booking(6L, 10, 11, BookingStatus.CONFIRMED));
        MvcTestResult result = tester.get()
                .uri("/api/bookings/availability")
                .param("resourceId", "6")
                .param("date", "2029-01-01")
                .with(helper.authenticated())
                .exchange();
        assertThat(result).hasStatus(HttpStatus.OK);
        var body = assertThat(result).bodyJson();
        body.extractingPath("$.availableSlots")
                .asInstanceOf(InstanceOfAssertFactories.LIST)
                .hasSize(2);
        body.extractingPath("$.resourceId")
                .isEqualTo(6);
        body.extractingPath("$.date")
                .isEqualTo("2029-01-01");
        body.extractingPath("$.timezone")
                .isEqualTo("UTC");
    }

    @Test
    void returns404WhenResourceDoesNotExist() {
        // given + when
        Long id = Long.MAX_VALUE;
        when(resourceLookup.getResource(id))
                .thenThrow(new ResourceNotFoundException(id));
        MvcTestResult result = tester.get()
                .uri("/api/bookings/availability")
                .param("resourceId", id.toString())
                .param("date", "2029-01-01")
                .with(helper.authenticated())
                .exchange();
        // then
        assertThat(result).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(result).bodyJson().extractingPath("$.detail")
                .asString().contains(id.toString());
        assertThat(repository.findAll()).isEmpty();
    }

    static Stream<Arguments> invalidFields() {
        return Stream.of(
                Arguments.of("abc", "13", "date"),
                Arguments.of(null, "13", "date"),
                Arguments.of("25thDecember2020", "13", "date"),
                Arguments.of("2029-01-01", "abc", "resourceId"),
                Arguments.of("2029-01-01", null, "resourceId"),
                Arguments.of("2029-01-01", "99th", "resourceId")
        );
    }


    @ParameterizedTest
    @MethodSource("invalidFields")
    void returns400ForInvalidRequest(String date, String id, String expectedFragment) {
        MvcTestResult result = tester.get()
                .uri("/api/bookings/availability")
                .param("resourceId", id)
                .param("date", date)
                .with(helper.authenticated())
                .exchange();
        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson()
                .extractingPath("$.detail")
                .asString()
                .contains(expectedFragment);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "resourceId |         13 | date",
            "date       | 2029-01-01 | resourceId",
    })
    void returns400ForMissingParam(String param, String value, String expectedFragment) {
        MvcTestResult result = tester.get()
                .uri("/api/bookings/availability")
                .param(param, value)
                .with(helper.authenticated())
                .exchange();
        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson()
                .extractingPath("$.detail")
                .asString()
                .contains(expectedFragment);
    }
}
